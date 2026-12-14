#pragma once
#include <stdint.h>

// Only verified timeouts count as a removal. A broken SPI link is unknown.
class CardPresence {
 public:
  enum State { Unknown, Empty, Present };
  State state() const { return stable; }

  bool update(State sample) {
    if (sample == Unknown || sample == stable) {
      count = 0;
      if (sample == stable) return false;
      stable = Unknown;
      return true;
    }
    if (sample != candidate) {
      candidate = sample;
      count = 0;
    }
    const uint8_t required = sample == Present ? 2 : 12;
    if (++count < required) return false;
    stable = sample;
    count = 0;
    return true;
  }

 private:
  State stable = Unknown;
  State candidate = Unknown;
  uint8_t count = 0;
};
