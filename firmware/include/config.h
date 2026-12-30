// Wiring and mechanical constants. Nothing here has been tried on hardware yet:
// check every pin against the board you actually buy before powering motors.
#pragma once
#include <stdint.h>

// ---- pins (ESP32 DevKit, 30- or 38-pin) ----
constexpr int PIN_PAN_STEP = 25;
constexpr int PIN_PAN_DIR = 26;
constexpr int PIN_TILT_STEP = 32;
constexpr int PIN_TILT_DIR = 33;
constexpr int PIN_ENABLE = 27;        // shared, active low
constexpr int PIN_TMC_RX = 16;        // UART2 to both drivers' PDN_UART pins
constexpr int PIN_TMC_TX = 17;        // through a 1 k resistor to the same line
constexpr int PIN_VMOTOR_SENSE = 34;  // motor supply through a divider (input-only pin)

// ---- drivers ----
constexpr uint8_t TMC_ADDR_PAN = 0;   // MS1/MS2 low
constexpr uint8_t TMC_ADDR_TILT = 1;  // MS1 high, MS2 low
constexpr float TMC_R_SENSE = 0.11f;  // ohms, as fitted on common TMC2209 boards
constexpr uint16_t RUN_CURRENT_MA = 800;
constexpr float HOLD_FRACTION = 0.4f; // holding current as a fraction of run current
constexpr uint16_t MICROSTEPS = 256;  // needs the serial link; pins alone stop at 64

// ---- mechanics ----
constexpr int32_t MOTOR_FULL_STEPS = 200;
constexpr float GEAR_RATIO = 16.0f;   // 16-tooth pinion on a 256-tooth ring
// Microsteps for one full turn of an axis: 200 * 256 * 16 = 819,200 (1.58 arcsec each).
constexpr int32_t STEPS_PER_REV = (int32_t)(MOTOR_FULL_STEPS * MICROSTEPS * GEAR_RATIO);

// ---- motion limits ----
constexpr float MAX_SPEED = 20000.0f; // microsteps per second (about 8.8 degrees per second)
constexpr float MAX_ACCEL = 120000.0f; // microsteps per second squared
// Default travel, in microsteps from the power-on position. The phone normally replaces
// these with SET_LIMITS once it knows where the axes really are.
constexpr int32_t DEFAULT_PAN_MIN = -STEPS_PER_REV;      // one turn either way
constexpr int32_t DEFAULT_PAN_MAX = STEPS_PER_REV;
constexpr int32_t DEFAULT_TILT_MIN = -(STEPS_PER_REV / 72);  // -5 degrees
constexpr int32_t DEFAULT_TILT_MAX = STEPS_PER_REV / 4;      // +90 degrees

// ---- safety ----
// If the phone says nothing for this long while an axis is moving, everything stops.
constexpr uint32_t SILENCE_TIMEOUT_MS = 3000;
constexpr float VMOTOR_DIVIDER = 11.0f;  // 100 k over 10 k
constexpr float VMOTOR_MIN = 9.0f;       // below this, report a fault and stop

// ---- step timer ----
constexpr uint32_t TICK_HZ = 40000;      // step interrupt rate; a step needs two ticks, so 20,000 steps/s at most
