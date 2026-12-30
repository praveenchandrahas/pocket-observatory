// The Bluetooth LE messages between the phone and the mount. Plain C++, tested on the
// computer. All numbers are little-endian. Positions are microsteps; speeds are
// microsteps per second.
//
// One service, two characteristics:
//   COMMAND (write)   one command per write, first byte is the command code
//   STATUS  (notify)  a 16-byte report, about ten times a second and after every command
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <string.h>

#define PO_SERVICE_UUID "7a1c0001-5f0b-4c5e-9d6a-706f636b6574"
#define PO_COMMAND_UUID "7a1c0002-5f0b-4c5e-9d6a-706f636b6574"
#define PO_STATUS_UUID  "7a1c0003-5f0b-4c5e-9d6a-706f636b6574"

enum class Cmd : uint8_t {
  Move = 0x01,        // axis u8, target i32, speed f32      go to a position
  Rate = 0x02,        // pan f32, tilt f32                    run both axes at constant speeds
  Stop = 0x03,        // (nothing)                            ramp both axes to a halt
  SetLimits = 0x04,   // axis u8, min i32, max i32            travel limits
  SetPosition = 0x05, // axis u8, position i32                "you are here"
  Enable = 0x06,      // on u8                                motor current on or off
  Ping = 0x07,        // (nothing)                            "still here"; resets the silence timer
  Halt = 0x08,        // (nothing)                            stop at once, no ramp
};

enum Fault : uint8_t {
  FAULT_NONE = 0,
  FAULT_LOW_VOLTAGE = 1,
  FAULT_DRIVER = 2,       // a TMC2209 did not answer or reports an error
  FAULT_SILENCE = 3,      // stopped because the phone went quiet while moving
  FAULT_BAD_COMMAND = 4,
};

enum StatusFlag : uint8_t {
  FLAG_PAN_MOVING = 1 << 0,
  FLAG_TILT_MOVING = 1 << 1,
  FLAG_ENABLED = 1 << 2,
  FLAG_PAN_LIMIT = 1 << 3,
  FLAG_TILT_LIMIT = 1 << 4,
};

struct Command {
  Cmd code;
  uint8_t axis = 0;      // 0 pan, 1 tilt
  int32_t a = 0;         // target, minimum or position
  int32_t b = 0;         // maximum
  float f1 = 0;          // speed, or pan rate
  float f2 = 0;          // tilt rate
  bool on = false;
};

struct Status {
  int32_t pan = 0;
  int32_t tilt = 0;
  uint8_t flags = 0;
  uint8_t fault = 0;
  uint16_t supplyMillivolts = 0;
  uint32_t uptimeMs = 0;
};

constexpr size_t STATUS_SIZE = 16;

namespace proto {

inline int32_t rdI32(const uint8_t* p) { int32_t v; memcpy(&v, p, 4); return v; }
inline float rdF32(const uint8_t* p) { float v; memcpy(&v, p, 4); return v; }
inline bool finite(float f) { return f == f && f - f == 0; }

// Returns false if the bytes are not a well-formed command.
inline bool parse(const uint8_t* d, size_t n, Command& c) {
  if (n < 1) return false;
  c = Command{};
  c.code = (Cmd)d[0];
  switch (c.code) {
    case Cmd::Move:
      if (n != 10 || d[1] > 1) return false;
      c.axis = d[1]; c.a = rdI32(d + 2); c.f1 = rdF32(d + 6);
      return finite(c.f1);
    case Cmd::Rate:
      if (n != 9) return false;
      c.f1 = rdF32(d + 1); c.f2 = rdF32(d + 5);
      return finite(c.f1) && finite(c.f2);
    case Cmd::SetLimits:
      if (n != 10 || d[1] > 1) return false;
      c.axis = d[1]; c.a = rdI32(d + 2); c.b = rdI32(d + 6);
      return c.a <= c.b;
    case Cmd::SetPosition:
      if (n != 6 || d[1] > 1) return false;
      c.axis = d[1]; c.a = rdI32(d + 2);
      return true;
    case Cmd::Enable:
      if (n != 2) return false;
      c.on = d[1] != 0;
      return true;
    case Cmd::Stop:
    case Cmd::Ping:
    case Cmd::Halt:
      return n == 1;
  }
  return false;
}

inline void encode(const Status& s, uint8_t out[STATUS_SIZE]) {
  memcpy(out, &s.pan, 4);
  memcpy(out + 4, &s.tilt, 4);
  out[8] = s.flags;
  out[9] = s.fault;
  memcpy(out + 10, &s.supplyMillivolts, 2);
  memcpy(out + 12, &s.uptimeMs, 4);
}

}  // namespace proto
