// One motor axis: position bookkeeping, travel limits and a trapezoidal speed ramp.
// Plain C++ with no Arduino calls, so it is tested on the computer (see test/).
//
// Two halves, because floating point is not safe inside an ESP32 interrupt:
//   tick()    integer only, called from the step timer interrupt at a fixed rate.
//             Returns the step to send on that tick and enforces the travel limits.
//   update()  called about 1,000 times a second from ordinary code. Works out the
//             speed the ramp allows and hands it to tick() as a per-tick increment.
#pragma once
#include <stdint.h>

class Axis {
 public:
  enum class Mode : uint8_t { Idle, Move, Rate, Stopping };

  Axis(float tickHz, float maxSpeed, float maxAccel, int32_t minPos, int32_t maxPos);

  // Go to an absolute position (microsteps), never faster than `speed`.
  void moveTo(int32_t target, float speed);
  // Run at a constant signed speed (microsteps per second) until told otherwise.
  // Fractions matter: sidereal tracking is only a few microsteps per second.
  void setRate(float speed);
  // Ramp down to a halt.
  void stop();
  // Drop all motion at once.
  void halt();

  void setLimits(int32_t minPos, int32_t maxPos);
  // Declare that the current physical position is `pos`.
  void setPosition(int32_t pos);

  // Interrupt half. Returns the step to emit on this tick: -1, 0 or +1.
  int8_t tick();
  // Planner half. `dt` is the time since the last call, in seconds.
  void update(float dt);

  int32_t position() const { return pos_; }
  float speed() const { return speed_; }
  bool moving() const { return mode_ != Mode::Idle; }
  bool atLimit() const { return limitHit_; }
  Mode mode() const { return mode_; }
  int32_t minPos() const { return min_; }
  int32_t maxPos() const { return max_; }
  float maxSpeed() const { return maxSpeed_; }

 private:
  static constexpr int32_t ONE = 1 << 30;  // one whole step in the accumulator's units
  void setSpeed(float s);

  const float tickHz_;
  const float maxSpeed_;
  const float maxAccel_;
  volatile int32_t min_, max_;
  volatile int32_t pos_ = 0;
  volatile int32_t target_ = 0;
  volatile int32_t inc_ = 0;        // accumulator increment per tick (speed)
  volatile int32_t acc_ = 0;        // fraction of a step accumulated so far
  volatile bool seekTarget_ = false; // tick() stops dead on target_ when set
  volatile bool arrived_ = false;
  volatile bool limitHit_ = false;
  float speed_ = 0;                 // current signed speed, microsteps per second
  float cruise_ = 0;                // speed asked for by the current command
  Mode mode_ = Mode::Idle;
};
