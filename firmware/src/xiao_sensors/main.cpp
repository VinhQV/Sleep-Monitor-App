#include <Arduino.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <time.h>
#include <HTTPClient.h>
#include <DHT.h>
#include <ArduinoJson.h>
#if __has_include("secrets.h")
#include "secrets.h"
#else
#include "VoiceConfig.example.h"
#endif

#include "SetupPortal.h"
#include "WakeClock.h"
#ifdef SLEEP_RC522
#include "CardReader.h"
#endif
#include "ServerTrust.h"

namespace {
constexpr uint8_t kLightPin = D0;  // ADC1 GPIO1, module AO
constexpr uint32_t kSampleMs = 5000;
constexpr uint8_t kClimatePin = D4;
DHT climate(kClimatePin, DHT11);
float temperature = NAN, humidity = NAN;
uint32_t lastClimate = 0;
bool climateRead = false;
String server;
bool setupOffered = false;
bool statusPending = true;
bool lastWifiConnected = false;
uint32_t lastSample = 0;
uint32_t lastStatus = 0;
uint32_t lastReconnect = 0;
String serialCommand;

void readConfiguration(){
  while(Serial.available()){
    const char c=Serial.read();
    if(c=='\n'){
      StaticJsonDocument<512> command;
      const bool valid=!deserializeJson(command,serialCommand);
      if(valid && command["diagnose"]==true){
        Serial.printf("Wi-Fi diagnostic: ssid=%s, status=%d, RSSI=%d, portal=%d\n",SetupPortal::ssid.c_str(),int(WiFi.status()),WiFi.RSSI(),SetupPortal::open);
#ifdef SLEEP_RC522
        CardReader::diagnose();
        Serial.printf("RC522 %s, presence=%d, buzzer GPIO=%d\n",CardReader::healthy()?"ready":"unavailable",int(CardReader::filter.state()),WakeClock::kBuzzer);
#endif
        const String network = command["ssid"] | SetupPortal::ssid;
        if(WiFi.status()!=WL_CONNECTED && !SetupPortal::trying &&
           (!SetupPortal::open || WiFi.softAPgetStationNum()==0)){
          WiFi.setAutoReconnect(false);
          WiFi.disconnect(false, false);
          delay(200);
          const int count=WiFi.scanNetworks();
          if(count<0){
            Serial.printf("Wi-Fi scan failed: %d\n",count);
          }else{
            Serial.printf("Wi-Fi scan completed: %d access points\n",count);
            int matches=0;
            for(int i=0;i<count;i++)if(WiFi.SSID(i)==network){
              ++matches;Serial.printf("Configured network visible: channel=%d, RSSI=%d, security=%d\n",WiFi.channel(i),WiFi.RSSI(i),int(WiFi.encryptionType(i)));
            }
            Serial.printf("Configured network matches: %d\n",matches);
          }
          WiFi.scanDelete();
          WiFi.setAutoReconnect(true);
          WiFi.begin(SetupPortal::ssid.c_str(),SetupPortal::pass.c_str());
          lastReconnect=millis();
        }
      }else if(valid && command["wifiOnly"]==true && command["ssid"].is<const char*>() &&
               command["password"].is<const char*>()){
        // Provision over USB without replacing the existing server or persisting a failed login.
        const String network = command["ssid"].as<String>();
        const String password = command["password"].as<String>();
        if (network.isEmpty() || network.length()>32 || password.length()>63 ||
            (!password.isEmpty() && password.length()<8) || SetupPortal::trying) {
          Serial.println("Wi-Fi configuration rejected");
        } else {
          if (SetupPortal::open) SetupPortal::stop();
          WiFi.setAutoReconnect(false);
          WiFi.disconnect(false,false);
          delay(150);
          WiFi.begin(network.c_str(), password.c_str());
          const uint32_t started=millis();
          while (WiFi.status()!=WL_CONNECTED && millis()-started<22000) delay(100);
          WiFi.setAutoReconnect(true);
          if (WiFi.status()==WL_CONNECTED && WiFi.SSID()==network) {
            SetupPortal::ssid=network;
            SetupPortal::pass=password;
            SetupPortal::prefs.putString("ssid",network);
            SetupPortal::prefs.putString("pass",password);
            Serial.println("Wi-Fi configuration saved");
          } else {
            WiFi.disconnect(false,false);
            WiFi.begin(SetupPortal::ssid.c_str(),SetupPortal::pass.c_str());
            Serial.println("Wi-Fi configuration failed");
          }
          lastWifiConnected=false;
          lastReconnect=millis();
        }
      }else if(valid&&command["server"].is<const char*>()&&command["key"].is<const char*>()){
        if(SetupPortal::configureServer(command["server"].as<String>(),command["key"].as<String>())){
          if(command["ssid"].is<const char*>()){
            if(SetupPortal::configureWifi(command["ssid"].as<String>(),command["password"]|""))Serial.println("Wi-Fi configuration saved");
            else Serial.println("Wi-Fi configuration rejected");
          }
          statusPending=true;lastStatus=0;lastSample=millis()-kSampleMs;
          if(SetupPortal::open)SetupPortal::stop();
          Serial.println(SetupPortal::url.startsWith("https://")?"Remote HTTPS configuration saved":"LAN server configuration saved");
          Serial.flush();delay(200);ESP.restart();
        }else Serial.println("Remote configuration rejected");
      }
      serialCommand="";
    }else if(c!='\r'){
      if(serialCommand.length()<500)serialCommand+=c;
      else serialCommand="";
    }
  }
}

bool postJson(const char* path, const String& body) {
  WiFiClient client;
  WiFiClientSecure secure;
  HTTPClient http;
  http.useHTTP10(true);
  http.setReuse(false);
  http.setConnectTimeout(5000);
  http.setTimeout(8000);
  const bool tls=server.startsWith("https://");
  if(tls && time(nullptr)<1700000000){Serial.println("Waiting for network time before HTTPS");return false;}
  secure.setCACert(kServerRootCertificates);
  secure.setHandshakeTimeout(8);
  if (!(tls?http.begin(secure, server+path):http.begin(client, server+path))) return false;
  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-API-Key", SetupPortal::key);
  const int status = http.POST(body);
  if (status != 200) {
    Serial.printf("HTTP %d: %s\n", status,
      status < 0 ? HTTPClient::errorToString(status).c_str() : "server rejected request");
  }
  if (status == 200 && !strcmp(path, "/api/device/environment")) WakeClock::receive(http.getString());
  http.end();
  return status == 200;
}

// RFID edges can trigger an immediate upload. Only poll the DHT11 on its
// own cadence, including while Wi-Fi or the server is unavailable.
void pollClimate() {
  const uint32_t now = millis();
  if (now < 2000 && !climateRead) return;
  if (climateRead && now - lastClimate < kSampleMs) return;
  lastClimate = now;
  climateRead = true;
  lastSample = now - kSampleMs;
  const float t = climate.readTemperature();
  const float h = climate.readHumidity();  // Same checksummed frame.
  if (!isfinite(t) || !isfinite(h) || t < 0 || t > 50 || h < 0 || h > 100 ||
      (t == 0 && h == 0)) {
    temperature = humidity = NAN;
    Serial.println("DHT11 unavailable on D4; ADC remains active");
    return;
  }
  temperature = t;
  humidity = h;
  Serial.printf("DHT11 D4: %.1f C, %.1f %%\n", t, h);
}

void sampleSensors() {
  DynamicJsonDocument doc(8192);
  WakeClock::report(doc.createNestedObject("wake"));
#ifdef SLEEP_RC522
  const auto card = CardReader::filter.state();
  if (card != CardPresence::Unknown) doc["rfid"] = card == CardPresence::Present;
#endif
  doc["temperature"] = nullptr;
  doc["humidity"] = nullptr;
  if (isfinite(temperature) && isfinite(humidity)) {
    doc["temperature"] = temperature;
    doc["humidity"] = humidity;
  }
  uint32_t raw = 0, millivolts = 0;
  for (int i = 0; i < 16; ++i) {
    raw += analogRead(kLightPin);
    millivolts += analogReadMilliVolts(kLightPin);
    delay(1);
  }
  doc["lightAdc"] = (raw + 8) / 16;
  doc["lightMillivolts"] = min(uint32_t(3300), (millivolts + 8) / 16);
  String payload;
  serializeJson(doc, payload);
  Serial.println(payload);
  if (postJson("/api/device/environment", payload)) Serial.println("Sensors synced");
  else statusPending=true;
}
}

void setup() {
  Serial.begin(115200);
  delay(1000);
  pinMode(kLightPin, INPUT);
  pinMode(LED_BUILTIN, OUTPUT);
  // A physical switch interrupts BAT+. Whenever power is present, run normally.
#ifdef SLEEP_RC522
  CardReader::begin();
#endif
  WakeClock::begin();
  lastSample = millis() - kSampleMs;
  analogReadResolution(12);
  analogSetPinAttenuation(kLightPin, ADC_11db);
  climate.begin();
  server = VOICE_SERVER_URL;
  while (server.endsWith("/")) server.remove(server.length() - 1);
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(true);
  WiFi.onEvent([](WiFiEvent_t, WiFiEventInfo_t info) {
    Serial.printf("Wi-Fi disconnected, reason=%u\n", info.wifi_sta_disconnected.reason);
  }, ARDUINO_EVENT_WIFI_STA_DISCONNECTED);
  SetupPortal::begin(VOICE_WIFI_SSID, VOICE_WIFI_PASSWORD, VOICE_SERVER_URL, VOICE_SERVER_KEY);
  Serial.println("DHT11 OUT=D4; light AO=D0");
  Serial.println("Power-switch firmware: powered ON; switch interrupts BAT+ (USB still powers board)");
}

void loop() {
  readConfiguration();
  SetupPortal::tick();
  pollClimate();
  server=SetupPortal::url;
#ifdef SLEEP_RC522
  // Send stable changes immediately, retaining the normal 5 s heartbeat.
  if (CardReader::tick()) lastSample = millis() - kSampleMs;
#endif
  const bool connected = WiFi.status() == WL_CONNECTED;
  if(SetupPortal::open){
    if(!SetupPortal::automatic || SetupPortal::trying || SetupPortal::closeAt ||
       WiFi.softAPgetStationNum()>0){delay(2);return;}
    if(connected)SetupPortal::stop();
  }
  if(connected)setupOffered=true;
  if(!setupOffered && millis()>60000){setupOffered=true;SetupPortal::start(true);return;}
  if (connected && !lastWifiConnected) {
    statusPending = true;
    lastStatus=millis()-kSampleMs;
    configTime(0,0,"time.google.com","pool.ntp.org");
    Serial.printf("Wi-Fi connected: %s\n", WiFi.localIP().toString().c_str());
  }
  lastWifiConnected = connected;
  if (!connected) {
    if (millis() - lastReconnect > 15000) {
      lastReconnect = millis();
      WiFi.reconnect();
    }
    delay(5);
    return;
  }
  if (statusPending) {
    if(millis()-lastStatus<kSampleMs){delay(5);return;}
    lastStatus = millis();
    // Announce ON before telemetry, including after a reboot from legacy OFF.
    // Power loss cannot send OFF; the server expires this heartbeat after 15 s.
    const bool ok = postJson("/api/device/status", "{\"enabled\":true}");
    statusPending = !ok;
    if (ok) Serial.println("Heartbeat synced (powered ON)");
    if (!ok) { delay(50); return; }
  }
  if (climateRead && !statusPending && millis() - lastSample >= kSampleMs) {
    lastSample = millis();
    sampleSensors();
  }
  delay(5);
}
