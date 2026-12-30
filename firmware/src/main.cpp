// Pocket Observatory mount controller.
//
// Deliberately simple: it steps two motors, counts the steps, enforces travel limits and
// stops if the phone goes quiet. All pointing and tracking decisions are made by the phone.
//
// NOT YET RUN ON HARDWARE. It compiles; nothing more has been checked.
#include <Arduino.h>
#include <NimBLEDevice.h>
#include <TMCStepper.h>

#include "axis.h"
#include "config.h"
#include "protocol.h"

static Axis pan(TICK_HZ, MAX_SPEED, MAX_ACCEL, DEFAULT_PAN_MIN, DEFAULT_PAN_MAX);
static Axis tilt(TICK_HZ, MAX_SPEED, MAX_ACCEL, DEFAULT_TILT_MIN, DEFAULT_TILT_MAX);

static TMC2209Stepper drvPan(&Serial2, TMC_R_SENSE, TMC_ADDR_PAN);
static TMC2209Stepper drvTilt(&Serial2, TMC_R_SENSE, TMC_ADDR_TILT);

static NimBLECharacteristic* statusChar = nullptr;
static volatile uint32_t lastHeardMs = 0;
static volatile uint8_t fault = FAULT_NONE;
static volatile bool motorsEnabled = false;
static volatile bool connected = false;
static volatile bool statusDue = false;
static portMUX_TYPE axisMux = portMUX_INITIALIZER_UNLOCKED;
static hw_timer_t* stepTimer = nullptr;

// ---- step interrupt: integer work only ----

static void IRAM_ATTR onStepTick() {
  // Finish the pulses started on the previous tick.
  digitalWrite(PIN_PAN_STEP, LOW);
  digitalWrite(PIN_TILT_STEP, LOW);
  portENTER_CRITICAL_ISR(&axisMux);
  const int8_t p = pan.tick();
  const int8_t t = tilt.tick();
  portEXIT_CRITICAL_ISR(&axisMux);
  if (p) {
    digitalWrite(PIN_PAN_DIR, p > 0);
    digitalWrite(PIN_PAN_STEP, HIGH);
  }
  if (t) {
    digitalWrite(PIN_TILT_DIR, t > 0);
    digitalWrite(PIN_TILT_STEP, HIGH);
  }
}

// ---- motors ----

static void setEnabled(bool on) {
  motorsEnabled = on;
  digitalWrite(PIN_ENABLE, on ? LOW : HIGH);
}

static bool setupDriver(TMC2209Stepper& d) {
  d.begin();
  d.pdn_disable(true);       // use the UART pin for serial, not power-down
  d.I_scale_analog(false);   // current set over serial, not by the trimmer
  d.toff(4);
  d.rms_current(RUN_CURRENT_MA, HOLD_FRACTION);
  d.microsteps(MICROSTEPS);
  d.intpol(true);
  d.en_spreadCycle(false);   // StealthChop: quiet and smooth at tracking speeds
  d.pwm_autoscale(true);
  d.TPOWERDOWN(20);          // drop to holding current soon after stopping
  return d.test_connection() == 0;
}

static void stopAll() {
  portENTER_CRITICAL(&axisMux);
  pan.stop();
  tilt.stop();
  portEXIT_CRITICAL(&axisMux);
}

// ---- commands ----

static void apply(const Command& c) {
  Axis& a = c.axis == 0 ? pan : tilt;
  // Commands that start motion are refused while a fault stands or the motors are off.
  const bool mayMove = motorsEnabled && fault != FAULT_LOW_VOLTAGE && fault != FAULT_DRIVER;
  portENTER_CRITICAL(&axisMux);
  switch (c.code) {
    case Cmd::Move: if (mayMove) a.moveTo(c.a, c.f1); break;
    case Cmd::Rate: if (mayMove) { pan.setRate(c.f1); tilt.setRate(c.f2); } break;
    case Cmd::Stop: pan.stop(); tilt.stop(); break;
    case Cmd::Halt: pan.halt(); tilt.halt(); break;
    case Cmd::SetLimits: a.setLimits(c.a, c.b); break;
    case Cmd::SetPosition: a.setPosition(c.a); break;
    case Cmd::Enable:
    case Cmd::Ping: break;
  }
  portEXIT_CRITICAL(&axisMux);
  if (c.code == Cmd::Enable) {
    if (!c.on) { portENTER_CRITICAL(&axisMux); pan.halt(); tilt.halt(); portEXIT_CRITICAL(&axisMux); }
    setEnabled(c.on && fault != FAULT_LOW_VOLTAGE && fault != FAULT_DRIVER);
  }
  // Hearing a valid command clears the "phone went quiet" fault.
  if (fault == FAULT_SILENCE || fault == FAULT_BAD_COMMAND) fault = FAULT_NONE;
}

class CommandCallbacks : public NimBLECharacteristicCallbacks {
  void onWrite(NimBLECharacteristic* ch, NimBLEConnInfo&) override {
    const NimBLEAttValue v = ch->getValue();
    Command c;
    if (proto::parse(v.data(), v.length(), c)) {
      lastHeardMs = millis();
      apply(c);
    } else {
      fault = FAULT_BAD_COMMAND;
    }
    statusDue = true;
  }
};

class ServerCallbacks : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer*, NimBLEConnInfo&) override {
    connected = true;
    lastHeardMs = millis();
  }
  void onDisconnect(NimBLEServer*, NimBLEConnInfo&, int) override {
    connected = false;
    stopAll();  // nobody is steering any more
    NimBLEDevice::startAdvertising();
  }
};

// ---- status ----

static uint16_t readSupplyMillivolts() {
  return (uint16_t)(analogReadMilliVolts(PIN_VMOTOR_SENSE) * VMOTOR_DIVIDER);
}

static void sendStatus(uint16_t supply) {
  Status s;
  s.pan = pan.position();
  s.tilt = tilt.position();
  s.flags = (pan.moving() ? FLAG_PAN_MOVING : 0) | (tilt.moving() ? FLAG_TILT_MOVING : 0) |
            (motorsEnabled ? FLAG_ENABLED : 0) | (pan.atLimit() ? FLAG_PAN_LIMIT : 0) |
            (tilt.atLimit() ? FLAG_TILT_LIMIT : 0);
  s.fault = fault;
  s.supplyMillivolts = supply;
  s.uptimeMs = millis();
  uint8_t buf[STATUS_SIZE];
  proto::encode(s, buf);
  statusChar->setValue(buf, STATUS_SIZE);
  if (connected) statusChar->notify();
}

// ---- setup and loop ----

void setup() {
  Serial.begin(115200);
  pinMode(PIN_ENABLE, OUTPUT);
  setEnabled(false);
  for (int pin : {PIN_PAN_STEP, PIN_PAN_DIR, PIN_TILT_STEP, PIN_TILT_DIR}) {
    pinMode(pin, OUTPUT);
    digitalWrite(pin, LOW);
  }
  analogSetPinAttenuation(PIN_VMOTOR_SENSE, ADC_11db);

  Serial2.begin(115200, SERIAL_8N1, PIN_TMC_RX, PIN_TMC_TX);
  delay(100);
  const bool panOk = setupDriver(drvPan);
  const bool tiltOk = setupDriver(drvTilt);
  if (!panOk || !tiltOk) {
    fault = FAULT_DRIVER;
    Serial.printf("TMC2209 not answering: pan %s, tilt %s\n", panOk ? "ok" : "MISSING", tiltOk ? "ok" : "MISSING");
  } else {
    // Energised from the start, at holding current, so the optic cannot swing.
    setEnabled(true);
  }

#if ESP_ARDUINO_VERSION_MAJOR >= 3
  stepTimer = timerBegin(1000000);
  timerAttachInterrupt(stepTimer, &onStepTick);
  timerAlarm(stepTimer, 1000000 / TICK_HZ, true, 0);
#else
  stepTimer = timerBegin(0, 80, true);  // 80 MHz / 80 = 1 MHz
  timerAttachInterrupt(stepTimer, &onStepTick, true);
  timerAlarmWrite(stepTimer, 1000000 / TICK_HZ, true);
  timerAlarmEnable(stepTimer);
#endif

  NimBLEDevice::init("Pocket Observatory");
  NimBLEServer* server = NimBLEDevice::createServer();
  server->setCallbacks(new ServerCallbacks());
  NimBLEService* service = server->createService(PO_SERVICE_UUID);
  NimBLECharacteristic* command =
      service->createCharacteristic(PO_COMMAND_UUID, NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR);
  command->setCallbacks(new CommandCallbacks());
  statusChar = service->createCharacteristic(PO_STATUS_UUID, NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::NOTIFY);
  service->start();
  NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
  adv->addServiceUUID(PO_SERVICE_UUID);
  adv->setName("Pocket Observatory");
  adv->start();
  Serial.println("Pocket Observatory mount ready");
}

void loop() {
  static uint32_t lastPlanUs = micros();
  static uint32_t lastStatusMs = 0;
  static uint32_t lowSince = 0;
  static uint16_t supply = 0;

  // Planner: about 1,000 times a second.
  const uint32_t nowUs = micros();
  const uint32_t elapsedUs = nowUs - lastPlanUs;
  if (elapsedUs >= 1000) {
    lastPlanUs = nowUs;
    const float dt = elapsedUs * 1e-6f;
    portENTER_CRITICAL(&axisMux);
    pan.update(dt);
    tilt.update(dt);
    portEXIT_CRITICAL(&axisMux);
  }

  const uint32_t nowMs = millis();

  // Stop if the phone has gone quiet while something is moving.
  if ((pan.moving() || tilt.moving()) && nowMs - lastHeardMs > SILENCE_TIMEOUT_MS && fault != FAULT_SILENCE) {
    stopAll();
    fault = FAULT_SILENCE;
    statusDue = true;
  }

  if (statusDue || nowMs - lastStatusMs >= 100) {
    statusDue = false;
    lastStatusMs = nowMs;
    supply = readSupplyMillivolts();
    // A supply that stays low for half a second is a fault; a brief dip is not.
    if (supply < VMOTOR_MIN * 1000) {
      if (lowSince == 0) lowSince = nowMs;
      if (nowMs - lowSince > 500 && fault != FAULT_LOW_VOLTAGE && fault != FAULT_DRIVER) {
        fault = FAULT_LOW_VOLTAGE;
        stopAll();
      }
    } else {
      lowSince = 0;
      if (fault == FAULT_LOW_VOLTAGE) fault = FAULT_NONE;
    }
    sendStatus(supply);
  }
}
