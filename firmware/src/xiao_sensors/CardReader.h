#pragma once
#include <Arduino.h>
#include <SPI.h>
#include <MFRC522.h>
#include "CardPresence.h"

namespace CardReader {
constexpr uint8_t kSelect = D1;
static MFRC522 reader(kSelect, MFRC522::UNUSED_PIN);
static CardPresence filter;
static uint32_t lastCheck;
static bool ready;
static byte lastStatus = 0xff;
static uint32_t badReads;

inline void diagnose() {
  Serial.printf("RC522 version=%02X TX=%02X wakeStatus=%u badReads=%lu\n",
                reader.PCD_ReadRegister(MFRC522::VersionReg),
                reader.PCD_ReadRegister(MFRC522::TxControlReg),
                lastStatus, static_cast<unsigned long>(badReads));
  Serial.printf("RC522 IRQ=%02X error=%02X FIFO=%02X control=%02X mode=%02X timer=%02X gain=%02X\n",
                reader.PCD_ReadRegister(MFRC522::ComIrqReg),
                reader.PCD_ReadRegister(MFRC522::ErrorReg),
                reader.PCD_ReadRegister(MFRC522::FIFOLevelReg),
                reader.PCD_ReadRegister(MFRC522::ControlReg),
                reader.PCD_ReadRegister(MFRC522::ModeReg),
                reader.PCD_ReadRegister(MFRC522::TReloadRegL),
                reader.PCD_ReadRegister(MFRC522::RFCfgReg));
}

inline bool healthy() {
  const byte version = reader.PCD_ReadRegister(MFRC522::VersionReg);
  return version != 0 && version != 0xff &&
         (reader.PCD_ReadRegister(MFRC522::TxControlReg) & 3) == 3;
}

inline void initialize() {
  reader.PCD_Init();
  // Let the field settle before polling, including after a communication error.
  delay(10);
  // The bedside reader is used at contact distance. Reduce short noise frames.
  reader.PCD_SetAntennaGain(MFRC522::RxGain_23dB);
  ready = healthy();
}

inline void begin() {
  // SS defaults to D7 on this board, which is already the snooze button.
  pinMode(kSelect, OUTPUT);
  digitalWrite(kSelect, HIGH);
  SPI.begin(D8, D9, D10, kSelect);
  initialize();
  Serial.println(ready ? "RC522 ready" : "RC522 unavailable");
}

inline CardPresence::State read() {
  if (!ready) initialize();
  if (!healthy()) {
    ready = false;
    return CardPresence::Unknown;
  }
  ready = true;
  // REQA alone misses a stationary card in HALT. Wake and halt it on every poll.
  byte answer[2];
  byte size = sizeof(answer);
  const auto result = reader.PICC_WakeupA(answer, &size);
  lastStatus = result;
  if (result == MFRC522::STATUS_OK || result == MFRC522::STATUS_COLLISION) {
    if (reader.PICC_ReadCardSerial()) reader.PICC_HaltA();
    return CardPresence::Present;
  }
  if (result == MFRC522::STATUS_TIMEOUT && healthy()) return CardPresence::Empty;
  ready = false;
  return CardPresence::Unknown;
}

inline bool tick() {
  const uint32_t now = millis();
  if (now - lastCheck < (ready ? 160u : 3000u)) return false;
  lastCheck = now;
  const auto sample = read();
  if (sample == CardPresence::Unknown) ++badReads;
  return filter.update(sample);
}
}
