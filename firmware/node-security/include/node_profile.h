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

#if defined(NODE_ENV_SIM)
constexpr const char* kBuildEnvName = "sim";
constexpr const char* kExpectedMotionSensor = "PIR";
constexpr const char* kExpectedDoorSensor = "SLIDE_SWITCH_REED_SIM";
constexpr const char* kExpectedModeSwitch = "NONE";
constexpr const char* kExpectedBuzzer = "BUZZER";
constexpr const char* kExpectedServo = "SERVO";
#elif defined(NODE_ENV_REAL)
constexpr const char* kBuildEnvName = "real";
constexpr const char* kExpectedMotionSensor = "PIR_HC_SR501";
constexpr const char* kExpectedDoorSensor = "REED_SWITCH";
constexpr const char* kExpectedModeSwitch = "HOME_AWAY_SWITCH";
constexpr const char* kExpectedBuzzer = "BUZZER";
constexpr const char* kExpectedServo = "SG90";
#endif

}  // namespace node_profile
