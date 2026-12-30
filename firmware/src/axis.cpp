#include "axis.h"

#include <math.h>

static float clampf(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

// Slowest speed used on the final approach to a target, so a move always finishes.
static const float CREEP = 100.0f;

Axis::Axis(float tickHz, float maxSpeed, float maxAccel, int32_t minPos, int32_t maxPos)
    : tickHz_(tickHz),
      // A step needs one tick high and one low, so half the tick rate is the ceiling.
      maxSpeed_(maxSpeed < tickHz * 0.5f ? maxSpeed : tickHz * 0.5f),
      maxAccel_(maxAccel),
      min_(minPos),
      max_(maxPos) {}

void Axis::setLimits(int32_t minPos, int32_t maxPos) {
  if (minPos > maxPos) return;
  min_ = minPos;
  max_ = maxPos;
}

void Axis::setPosition(int32_t pos) {
  halt();
  pos_ = pos;
  target_ = pos;
}

void Axis::setSpeed(float s) {
  speed_ = s;
  inc_ = (int32_t)lroundf(s / tickHz_ * (float)ONE);
}

void Axis::moveTo(int32_t target, float speed) {
  if (target < min_) target = min_;
  if (target > max_) target = max_;
  seekTarget_ = false;
  target_ = target;
  arrived_ = (target == pos_);
  cruise_ = clampf(fabsf(speed), CREEP, maxSpeed_);
  limitHit_ = false;
  seekTarget_ = true;
  mode_ = Mode::Move;
}

void Axis::setRate(float speed) {
  seekTarget_ = false;
  cruise_ = clampf(speed, -maxSpeed_, maxSpeed_);
  limitHit_ = false;
  mode_ = (cruise_ == 0 && speed_ == 0) ? Mode::Idle : Mode::Rate;
}

void Axis::stop() {
  seekTarget_ = false;
  if (mode_ != Mode::Idle) mode_ = Mode::Stopping;
}

void Axis::halt() {
  seekTarget_ = false;
  inc_ = 0;
  acc_ = 0;
  speed_ = 0;
  mode_ = Mode::Idle;
}

int8_t Axis::tick() {
  const int32_t inc = inc_;
  if (inc == 0) return 0;
  int32_t acc = acc_ + inc;
  int8_t step = 0;
  if (acc >= ONE) {
    acc -= ONE;
    step = 1;
  } else if (acc <= -ONE) {
    acc += ONE;
    step = -1;
  }
  if (step != 0) {
    const int32_t p = pos_;
    // Travel limits are absolute: no step is ever sent past them.
    if ((step > 0 && p >= max_) || (step < 0 && p <= min_)) {
      limitHit_ = true;
      inc_ = 0;
      acc_ = 0;
      return 0;
    }
    pos_ = p + step;
    if (seekTarget_ && p + step == target_) {
      arrived_ = true;
      inc_ = 0;
      acc = 0;
    }
  }
  acc_ = acc;
  return step;
}

void Axis::update(float dt) {
  if (mode_ == Mode::Idle) return;

  // The interrupt stopped us at a travel limit.
  if (limitHit_ && inc_ == 0) {
    speed_ = 0;
    mode_ = Mode::Idle;
    seekTarget_ = false;
    return;
  }

  float wanted = 0;
  if (mode_ == Mode::Move) {
    if (arrived_) {
      speed_ = 0;
      seekTarget_ = false;
      mode_ = Mode::Idle;
      return;
    }
    const float remaining = (float)(target_ - pos_);
    const float dir = remaining >= 0 ? 1.0f : -1.0f;
    // The fastest speed from which the ramp can still stop on the target.
    // The distance is shortened by what will be covered before the next update, so the
    // axis is down to a creep when the interrupt stops it on the target.
    float room = fabsf(remaining) - fabsf(speed_) * dt - 1.0f;
    if (room < 0) room = 0;
    float brake = sqrtf(2.0f * maxAccel_ * room);
    if (brake < CREEP) brake = CREEP;
    wanted = dir * (brake < cruise_ ? brake : cruise_);
  } else if (mode_ == Mode::Rate) {
    wanted = cruise_;
    // Brake early enough to stop on a travel limit instead of running into it. Once
    // braking for a limit has begun it is seen through to a standstill.
    const int32_t p = pos_;
    const float stopDist = speed_ * speed_ / (2.0f * maxAccel_) + fabsf(speed_) * dt + 2.0f;
    if (wanted > 0 && (float)(max_ - p) <= stopDist) limitHit_ = true;
    if (wanted < 0 && (float)(p - min_) <= stopDist) limitHit_ = true;
    if (limitHit_) wanted = 0;
  }

  // Move the current speed towards the wanted one, limited by the acceleration.
  const float dv = maxAccel_ * dt;
  float next = wanted;
  if (wanted > speed_ + dv) next = speed_ + dv;
  if (wanted < speed_ - dv) next = speed_ - dv;
  setSpeed(next);

  if (next == 0 && mode_ != Mode::Move) {
    if (mode_ == Mode::Stopping || limitHit_ || cruise_ == 0) {
      acc_ = 0;
      mode_ = Mode::Idle;
    }
  }
}
