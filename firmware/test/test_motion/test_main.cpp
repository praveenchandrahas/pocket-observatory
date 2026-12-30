// Tests for the motion logic and the message format. Run with: pio test -e native
#include <math.h>
#include <initializer_list>
#include <unity.h>

#include "../../src/axis.cpp"
#include "axis.h"
#include "protocol.h"

static const float TICK = 40000;
static const float VMAX = 20000;
static const float AMAX = 120000;

// Runs the axis the way the firmware does: the interrupt half every tick, the planner
// every 40 ticks (1 ms). Tracks the worst speed and acceleration seen.
struct Sim {
  Axis& a;
  float peakSpeed = 0, peakAccel = 0;
  long ticks = 0;
  explicit Sim(Axis& ax) : a(ax) {}
  void run(float seconds) {
    const long n = (long)(seconds * TICK);
    for (long i = 0; i < n; i++, ticks++) {
      if (ticks % 40 == 0) {
        const float before = a.speed();
        a.update(0.001f);
        peakAccel = fmaxf(peakAccel, fabsf(a.speed() - before) / 0.001f);
        peakSpeed = fmaxf(peakSpeed, fabsf(a.speed()));
      }
      a.tick();
    }
  }
  bool runUntilIdle(float maxSeconds) {
    const long n = (long)(maxSeconds * TICK);
    for (long i = 0; i < n && a.moving(); i += 40) run(0.001f);
    return !a.moving();
  }
};

void setUp() {}
void tearDown() {}

void test_move_lands_exactly_on_target() {
  for (int32_t target : {1, -1, 7, 1000, -1000, 123457, -400000}) {
    Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
    Sim s(a);
    a.moveTo(target, VMAX);
    TEST_ASSERT_TRUE(s.runUntilIdle(60));
    TEST_ASSERT_EQUAL_INT32(target, a.position());
    TEST_ASSERT_EQUAL_FLOAT(0, a.speed());
  }
}

void test_move_respects_speed_and_acceleration() {
  Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
  Sim s(a);
  a.moveTo(300000, 12000);
  TEST_ASSERT_TRUE(s.runUntilIdle(60));
  TEST_ASSERT_TRUE(s.peakSpeed <= 12000.5f);
  TEST_ASSERT_TRUE(s.peakSpeed > 11900);
  TEST_ASSERT_TRUE(s.peakAccel <= AMAX * 1.01f);
}

void test_move_can_be_retargeted_mid_flight() {
  Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
  Sim s(a);
  a.moveTo(200000, VMAX);
  s.run(1.0f);
  a.moveTo(-5000, VMAX);
  TEST_ASSERT_TRUE(s.runUntilIdle(60));
  TEST_ASSERT_EQUAL_INT32(-5000, a.position());
  TEST_ASSERT_TRUE(s.peakAccel <= AMAX * 1.01f);
}

void test_move_is_clamped_to_limits() {
  Axis a(TICK, VMAX, AMAX, -100, 5000);
  Sim s(a);
  a.moveTo(999999, VMAX);
  TEST_ASSERT_TRUE(s.runUntilIdle(60));
  TEST_ASSERT_EQUAL_INT32(5000, a.position());
}

void test_tracking_rate_is_accurate() {
  // Sidereal rate on a 16:1 axis is about 9.5 microsteps per second.
  for (float rate : {9.5f, -9.5f, 0.75f, 333.3f}) {
    Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
    Sim s(a);
    a.setRate(rate);
    s.run(100);
    TEST_ASSERT_INT32_WITHIN(1, (int32_t)lroundf(rate * 100), a.position());
  }
}

void test_rate_stops_at_limit_without_crossing() {
  Axis a(TICK, VMAX, AMAX, -20000, 20000);
  Sim s(a);
  a.setRate(VMAX);
  int32_t peak = 0;
  for (int i = 0; i < 5000 && a.moving(); i++) { s.run(0.001f); if (a.position() > peak) peak = a.position(); }
  TEST_ASSERT_FALSE(a.moving());
  TEST_ASSERT_TRUE(a.atLimit());
  TEST_ASSERT_TRUE(peak <= 20000);
  TEST_ASSERT_TRUE(a.position() > 19000);
  TEST_ASSERT_TRUE(s.peakAccel <= AMAX * 1.01f);
  // Driving away from the limit still works.
  a.setRate(-1000);
  s.run(1);
  TEST_ASSERT_TRUE(a.position() < 19500);
}

void test_hard_limit_holds_even_if_planner_stalls() {
  Axis a(TICK, VMAX, AMAX, -500, 500);
  Sim s(a);
  a.setRate(5000);
  s.run(0.05f);
  // The planner never runs again; only the interrupt half does.
  for (long i = 0; i < 400000; i++) a.tick();
  TEST_ASSERT_TRUE(a.position() <= 500);
  TEST_ASSERT_TRUE(a.atLimit());
}

void test_stop_ramps_down() {
  Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
  Sim s(a);
  a.setRate(VMAX);
  s.run(1);
  const int32_t at = a.position();
  a.stop();
  TEST_ASSERT_TRUE(s.runUntilIdle(5));
  const int32_t coast = a.position() - at;
  // v^2 / 2a = 1,667 microsteps.
  TEST_ASSERT_INT32_WITHIN(60, 1667, coast);
  TEST_ASSERT_TRUE(s.peakAccel <= AMAX * 1.01f);
}

void test_halt_is_immediate() {
  Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
  Sim s(a);
  a.setRate(VMAX);
  s.run(1);
  a.halt();
  const int32_t at = a.position();
  s.run(1);
  TEST_ASSERT_EQUAL_INT32(at, a.position());
  TEST_ASSERT_FALSE(a.moving());
}

void test_speed_is_capped() {
  Axis a(TICK, 1e9f, AMAX, -10000000, 10000000);
  TEST_ASSERT_EQUAL_FLOAT(TICK / 2, a.maxSpeed());
  Sim s(a);
  a.setRate(1e9f);
  s.run(2);
  TEST_ASSERT_TRUE(s.peakSpeed <= TICK / 2 + 0.5f);
}

void test_set_position() {
  Axis a(TICK, VMAX, AMAX, -1000000, 1000000);
  a.setPosition(4242);
  TEST_ASSERT_EQUAL_INT32(4242, a.position());
  Sim s(a);
  a.moveTo(4300, VMAX);
  TEST_ASSERT_TRUE(s.runUntilIdle(5));
  TEST_ASSERT_EQUAL_INT32(4300, a.position());
}

void test_protocol_parse() {
  Command c;
  uint8_t move[10] = {0x01, 1};
  int32_t target = -123456; float speed = 2500.5f;
  memcpy(move + 2, &target, 4); memcpy(move + 6, &speed, 4);
  TEST_ASSERT_TRUE(proto::parse(move, 10, c));
  TEST_ASSERT_EQUAL_UINT8(1, c.axis);
  TEST_ASSERT_EQUAL_INT32(-123456, c.a);
  TEST_ASSERT_EQUAL_FLOAT(2500.5f, c.f1);

  TEST_ASSERT_FALSE(proto::parse(move, 9, c));   // too short
  move[1] = 2;
  TEST_ASSERT_FALSE(proto::parse(move, 10, c));  // no such axis
  move[1] = 0;
  float nan = NAN; memcpy(move + 6, &nan, 4);
  TEST_ASSERT_FALSE(proto::parse(move, 10, c));  // not a number

  uint8_t rate[9] = {0x02};
  float p = 9.5f, t = -3.25f; memcpy(rate + 1, &p, 4); memcpy(rate + 5, &t, 4);
  TEST_ASSERT_TRUE(proto::parse(rate, 9, c));
  TEST_ASSERT_EQUAL_FLOAT(9.5f, c.f1);
  TEST_ASSERT_EQUAL_FLOAT(-3.25f, c.f2);

  uint8_t limits[10] = {0x04, 0};
  int32_t lo = 100, hi = -100; memcpy(limits + 2, &lo, 4); memcpy(limits + 6, &hi, 4);
  TEST_ASSERT_FALSE(proto::parse(limits, 10, c)); // minimum above maximum

  uint8_t stop[1] = {0x03};
  TEST_ASSERT_TRUE(proto::parse(stop, 1, c));
  uint8_t unknown[1] = {0x7f};
  TEST_ASSERT_FALSE(proto::parse(unknown, 1, c));
  TEST_ASSERT_FALSE(proto::parse(unknown, 0, c));
}

void test_protocol_status_layout() {
  Status s;
  s.pan = 0x01020304; s.tilt = -2; s.flags = FLAG_PAN_MOVING | FLAG_ENABLED; s.fault = FAULT_SILENCE;
  s.supplyMillivolts = 12100; s.uptimeMs = 0xA0B0C0D0;
  uint8_t out[STATUS_SIZE];
  proto::encode(s, out);
  const uint8_t expect[STATUS_SIZE] = {0x04, 0x03, 0x02, 0x01, 0xFE, 0xFF, 0xFF, 0xFF, 0x05, 0x03, 0x44, 0x2F, 0xD0, 0xC0, 0xB0, 0xA0};
  TEST_ASSERT_EQUAL_UINT8_ARRAY(expect, out, STATUS_SIZE);
}

int main() {
  UNITY_BEGIN();
  RUN_TEST(test_move_lands_exactly_on_target);
  RUN_TEST(test_move_respects_speed_and_acceleration);
  RUN_TEST(test_move_can_be_retargeted_mid_flight);
  RUN_TEST(test_move_is_clamped_to_limits);
  RUN_TEST(test_tracking_rate_is_accurate);
  RUN_TEST(test_rate_stops_at_limit_without_crossing);
  RUN_TEST(test_hard_limit_holds_even_if_planner_stalls);
  RUN_TEST(test_stop_ramps_down);
  RUN_TEST(test_halt_is_immediate);
  RUN_TEST(test_speed_is_capped);
  RUN_TEST(test_set_position);
  RUN_TEST(test_protocol_parse);
  RUN_TEST(test_protocol_status_layout);
  return UNITY_END();
}
