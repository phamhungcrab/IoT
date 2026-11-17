#pragma once

#include <stdint.h>

#if defined(NODE_ENV_SIM) && defined(NODE_ENV_REAL)
#error "Define exactly one of NODE_ENV_SIM or NODE_ENV_REAL."
#elif !defined(NODE_ENV_SIM) && !defined(NODE_ENV_REAL)
#error "Either NODE_ENV_SIM or NODE_ENV_REAL must be defined."
#endif

namespace node_profile {

constexpr const char* kNodeId = "node-b";
constexpr const char* kNodeRole = "security";
constexpr uint32_t kSerialBaudRate = 115200UL;
constexpr uint32_t kHeartbeatIntervalMs = 5000UL;

// Digital input pins (ESP-WROOM-32 DevKit; 3.3V logic only, NEVER apply 5V directly to GPIO).
// Physical HOME/AWAY switch (planned GPIO33) remains disabled until switch arbitration is approved.
constexpr uint8_t kPirInputPin = 27U;
constexpr uint8_t kReedSwitchInputPin = 32U;
constexpr uint32_t kInputSampleIntervalMs = 10UL;

// Digital alarm output pins (ESP-WROOM-32 DevKit; 3.3V logic only).
// Servo (planned GPIO19) and physical HOME/AWAY switch (planned GPIO33) remain disabled.
constexpr uint8_t kBuzzerOutputPin = 18U;
constexpr uint8_t kAlarmLedOutputPin = 26U;

#if defined(NODE_ENV_SIM)
constexpr const char* kBuildEnvName = "sim";
constexpr const char* kExpectedMotionSensor = "PIR";
constexpr const char* kExpectedDoorSensor = "SLIDE_SWITCH_REED_SIM";
constexpr const char* kExpectedModeSwitch = "NONE";
constexpr const char* kExpectedBuzzer = "BUZZER";
constexpr const char* kExpectedServo = "SERVO";
// Centralized input polarity for SIM:
// - PIR digital output: HIGH => motion detected.
// - Door switch to GND with INPUT_PULLUP: LOW => CLOSED (door_open=false), HIGH => OPEN (door_open=true).
constexpr bool kPirMotionActiveHigh = true;
constexpr bool kReedDoorOpenHigh = true;
constexpr bool kReedUseInternalPullup = true;
// Centralized output polarity for SIM (ACTIVE_HIGH assumption; GPIO18 is alarm logic signal only):
constexpr bool kBuzzerActiveHigh = true;
constexpr bool kAlarmLedActiveHigh = true;
#elif defined(NODE_ENV_REAL)
constexpr const char* kBuildEnvName = "real";
constexpr const char* kExpectedMotionSensor = "PIR_HC_SR501";
constexpr const char* kExpectedDoorSensor = "REED_SWITCH";
constexpr const char* kExpectedModeSwitch = "HOME_AWAY_SWITCH";
constexpr const char* kExpectedBuzzer = "BUZZER";
constexpr const char* kExpectedServo = "SG90";
// Centralized input polarity for REAL (re-verify against physical HC-SR501 / reed module before wiring):
// - HC-SR501 OUT (3.3V logic): HIGH => motion detected.
// - Proposed reed switch wired GPIO32 <-> GND with INPUT_PULLUP: LOW => CLOSED, HIGH => OPEN.
constexpr bool kPirMotionActiveHigh = true;
constexpr bool kReedDoorOpenHigh = true;
constexpr bool kReedUseInternalPullup = true;
// Centralized output polarity for REAL (ACTIVE_HIGH assumption; verify physical active buzzer/3.3V driver & LED wiring):
// - NEVER drive a 5V or over-current buzzer directly from GPIO18; use active buzzer / 3.3V-compatible driver.
constexpr bool kBuzzerActiveHigh = true;
constexpr bool kAlarmLedActiveHigh = true;
#endif

}  // namespace node_profile
