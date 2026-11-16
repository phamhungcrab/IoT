#include <Arduino.h>
#include <stdint.h>

#include "command_guard.h"
#include "node_profile.h"
#include "node_security.h"
#include "utc_time.h"

namespace {

node_sec::SecurityController g_security;
node_sec::CommandGuard g_command_guard;
uint32_t g_last_heartbeat_ms = 0;
uint32_t g_heartbeat_seq = 0;

void logBootBanner() {
    const node_sec::SecurityState& sec_state = g_security.state();

    Serial.println();
    Serial.println(F("========================================"));
    Serial.print(F("node_id="));
    Serial.print(node_profile::kNodeId);
    Serial.print(F(" role="));
    Serial.print(node_profile::kNodeRole);
    Serial.print(F(" env="));
    Serial.println(node_profile::kBuildEnvName);

    Serial.print(F("planned_inputs: motion="));
    Serial.print(node_profile::kExpectedMotionSensor);
    Serial.print(F(" door="));
    Serial.print(node_profile::kExpectedDoorSensor);
    Serial.print(F(" mode_switch="));
    Serial.println(node_profile::kExpectedModeSwitch);

    Serial.print(F("planned_actuators: buzzer="));
    Serial.print(node_profile::kExpectedBuzzer);
    Serial.print(F(" servo="));
    Serial.println(node_profile::kExpectedServo);

    Serial.print(F("security_safe_boot: mode="));
    Serial.print(node_sec::SecurityController::modeToString(sec_state.mode));
    Serial.print(F(" alarm_on="));
    Serial.print(sec_state.alarm_on ? F("true") : F("false"));
    Serial.print(F(" servo_angle="));
    Serial.print(sec_state.servo_angle);
    Serial.print(F(" servo_move_requested="));
    Serial.println(sec_state.servo_move_requested ? F("true") : F("false"));

    Serial.print(F("command_guard: target_device="));
    Serial.print(g_command_guard.expectedDeviceId());
    Serial.print(F(" dedup_cap="));
    Serial.print(static_cast<unsigned long>(g_command_guard.dedupCapacity()));
    Serial.print(F(" dedup_storage=ram_volatile_lost_on_reboot utc_format="));
    Serial.println(node_sec::UtcParser::expectedFormat());

    Serial.print(F("cpu_freq_mhz="));
    Serial.print(getCpuFrequencyMhz());
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
    Serial.println(F("status=baseline_ready loop_mode=non_blocking"));
    Serial.println(F("========================================"));
}

void logHeartbeat(uint32_t now_ms) {
    const node_sec::SecurityState& sec_state = g_security.state();

    ++g_heartbeat_seq;
    Serial.print(F("[heartbeat] node="));
    Serial.print(node_profile::kNodeId);
    Serial.print(F(" env="));
    Serial.print(node_profile::kBuildEnvName);
    Serial.print(F(" mode="));
    Serial.print(node_sec::SecurityController::modeToString(sec_state.mode));
    Serial.print(F(" alarm="));
    Serial.print(sec_state.alarm_on ? 1 : 0);
    Serial.print(F(" servo_deg="));
    Serial.print(sec_state.servo_angle);
    Serial.print(F(" seq="));
    Serial.print(g_heartbeat_seq);
    Serial.print(F(" uptime_ms="));
    Serial.print(now_ms);
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
}

}  // namespace

void setup() {
    Serial.begin(node_profile::kSerialBaudRate);
    logBootBanner();
    g_last_heartbeat_ms = millis();
}

void loop() {
    const uint32_t now_ms = millis();
    // Unsigned delta preserves correctness across the 32-bit millis() rollover.
    if (now_ms - g_last_heartbeat_ms >= node_profile::kHeartbeatIntervalMs) {
        g_last_heartbeat_ms = now_ms;
        logHeartbeat(now_ms);
    }
}
