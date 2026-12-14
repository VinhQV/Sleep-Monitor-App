#pragma once
#include <Arduino.h>
#include <ArduinoJson.h>
#include <Preferences.h>
#include <time.h>

namespace WakeClock {
constexpr int kLimit = 16;
constexpr int kBuzzer = D3, kStop = D6, kLater = D7;
struct Entry {
  char id[41];
  int64_t at, handled, later, pendingAt;
  int minute, days, offset;
  bool pending;
};
struct Schedule {
  int version;
  int count;
  Entry rows[kLimit];
};
static Schedule current{};
static Preferences storage;
static SemaphoreHandle_t mutex;

inline int64_t occurrence(const Entry& entry, int64_t now) {
  if (entry.later > 0 && now >= entry.later && now < entry.later + 600000) return entry.later;
  if (now < entry.at) return 0;
  if (now < entry.at + 600000) return entry.at;
  if (!entry.days) return 0;
  const int64_t offset = int64_t(entry.offset) * 60000;
  const int64_t day = (now + offset) / 86400000;
  for (int64_t d = day; d >= day - 1; --d) {
    const int weekday = (d + 3) % 7;
    const int64_t start = d * 86400000 - offset + entry.minute * 60000LL;
    if ((entry.days & (1 << weekday)) && start > entry.at && start <= now && now < start + 600000) return start;
  }
  return 0;
}

inline bool persist(const Schedule& schedule) {
  return storage.putBytes("schedule", &schedule, sizeof(schedule)) == sizeof(schedule);
}

// Run independently of DNS, TLS and the Wi-Fi setup portal.
inline void task(void*) {
  bool pressed = false;
  for (;;) {
    const int64_t now = int64_t(time(nullptr)) * 1000;
    const bool stop = digitalRead(kStop) == LOW;
    const bool later = digitalRead(kLater) == LOW;
    bool active = false, changed = false;
    xSemaphoreTake(mutex, portMAX_DELAY);
    for (int i = 0; i < current.count; ++i) {
      auto& row = current.rows[i];
      const auto due = occurrence(row, now);
      if (!due || due <= row.handled) continue;
      if (!pressed && (stop || later)) {
        // If a snooze expires before reconnecting, the phone still knows the original occurrence.
        if (!row.pending) row.pendingAt = due;
        row.handled = due;
        row.later = stop ? 0 : now + 300000;
        row.pending = true;
        changed = true;
      } else active = true;
    }
    if (changed) persist(current);
    xSemaphoreGive(mutex);
    pressed = stop || later;
    const bool on = active && millis() % 1000 < 450;
    digitalWrite(LED_BUILTIN, on ? LOW : HIGH);
    digitalWrite(kBuzzer, on ? HIGH : LOW);
    vTaskDelay(pdMS_TO_TICKS(50));
  }
}

inline void begin() {
  pinMode(kBuzzer, OUTPUT);
  digitalWrite(kBuzzer, LOW);
  pinMode(kStop, INPUT_PULLUP);
  pinMode(kLater, INPUT_PULLUP);
  mutex = xSemaphoreCreateMutex();
  storage.begin("wake", false);
  if (storage.getBytesLength("schedule") == sizeof(current)) storage.getBytes("schedule", &current, sizeof(current));
  if (current.count < 0 || current.count > kLimit) current = {};
  xTaskCreate(task, "wake-clock", 4096, nullptr, 2, nullptr);
}

inline void report(JsonObject wake) {
  const int64_t now = int64_t(time(nullptr)) * 1000;
  xSemaphoreTake(mutex, portMAX_DELAY);
  wake["version"] = current.version;
  wake["clock"] = now > 1700000000000LL;
  auto active = wake.createNestedArray("active");
  auto events = wake.createNestedArray("events");
  for (int i = 0; i < current.count; ++i) {
    const auto& row = current.rows[i];
    auto due = occurrence(row, now);
    if (due > row.handled) active.add(String(row.id));
    if (row.pending) {
      auto event = events.createNestedObject();
      event["id"] = String(row.id);
      event["at"] = row.pendingAt;
      event["until"] = row.later;
    }
  }
  xSemaphoreGive(mutex);
}

inline void receive(const String& response) {
  DynamicJsonDocument doc(10240);
  if (deserializeJson(doc, response)) return;
  JsonObject wake = doc["wake"];
  if (!wake["version"].is<int>()) return;
  JsonArray rows = wake["alarms"];
  if (rows.size() > kLimit) return;
  xSemaphoreTake(mutex, portMAX_DELAY);
  static Schedule next;
  next = current;
  bool changed = false;
  if (!rows.isNull()) {
    next.version = wake["version"];
    next.count = 0;
    for (JsonObject row : rows) {
      Entry fresh{};
      strlcpy(fresh.id, row["id"] | "", sizeof(fresh.id));
      fresh.at = row["at"].as<int64_t>();
      fresh.minute = row["minute"];
      fresh.days = row["days"];
      fresh.offset = row["offset"];
      for (int i = 0; i < current.count; ++i) {
        const auto& prior = current.rows[i];
        if (!strcmp(prior.id, fresh.id) && prior.at == fresh.at) {
          fresh.handled = prior.handled;
          fresh.pending = prior.pending;
          fresh.pendingAt = prior.pendingAt;
          fresh.later = prior.later;
        }
      }
      next.rows[next.count++] = fresh;
    }
    changed = true;
  }
  for (const char* id : wake["accepted"].as<JsonArray>()) {
    for (int i = 0; i < next.count; ++i) {
      if (id && !strcmp(next.rows[i].id, id)) {
        next.rows[i].pending = false;
        changed = true;
      }
    }
  }
  if (changed && persist(next)) current = next;
  xSemaphoreGive(mutex);
}
}
