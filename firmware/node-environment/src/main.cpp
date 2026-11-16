#include <Arduino.h>
#include <stdint.h>

#include "command_guard.h"
#include "node_automation.h"
#include "node_profile.h"
#include "utc_time.h"

namespace {

node_env::AutomationController g_automation;
node_env::CommandGuard g_command_guard;
uint32_t g_last_heartbeat_ms = 0;
uint32_t g_heartbeat_seq = 0;

void logBootBanner() {
    const node_env::AutomationState& auto_state = g_automation.state();

    Serial.println();
    Serial.println(F("========================================"));
    Serial.print(F("node_id="));
    Serial.print(node_profile::kNodeId);
    Serial.print(F(" role="));
    Serial.print(node_profile::kNodeRole);
    Serial.print(F(" env="));
    Serial.println(node_profile::kBuildEnvName);

    Serial.print(F("planned_sensors: temp_hum="));
    Serial.print(node_profile::kExpectedTempHumSensor);
    Serial.print(F(" light="));
    Serial.println(node_profile::kExpectedLightSensor);

    Serial.print(F("automation_safe_boot: mode="));
    Serial.print(node_env::AutomationController::modeToString(auto_state.mode));
    Serial.print(F(" lamp_on="));
    Serial.print(auto_state.lamp_on ? F("true") : F("false"));
    Serial.print(F(" fan_on="));
    Serial.print(auto_state.fan_on ? F("true") : F("false"));
    Serial.print(F(" sensor_health="));
    Serial.println(node_env::AutomationController::healthToString(auto_state.sensor_health));

    Serial.print(F("command_guard: dedup_cap="));
    Serial.print(static_cast<unsigned long>(g_command_guard.dedupCapacity()));
    Serial.print(F(" dedup_storage=ram_volatile_lost_on_reboot utc_format="));
    Serial.println(node_env::UtcParser::expectedFormat());

    Serial.print(F("cpu_freq_mhz="));
    Serial.print(getCpuFrequencyMhz());
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
    Serial.println(F("status=baseline_ready loop_mode=non_blocking"));
    Serial.println(F("========================================"));
}

void logHeartbeat(uint32_t now_ms) {
    const node_env::AutomationState& auto_state = g_automation.state();

    ++g_heartbeat_seq;
    Serial.print(F("[heartbeat] node="));
    Serial.print(node_profile::kNodeId);
    Serial.print(F(" env="));
    Serial.print(node_profile::kBuildEnvName);
    Serial.print(F(" mode="));
    Serial.print(node_env::AutomationController::modeToString(auto_state.mode));
    Serial.print(F(" lamp="));
    Serial.print(auto_state.lamp_on ? 1 : 0);
    Serial.print(F(" fan="));
    Serial.print(auto_state.fan_on ? 1 : 0);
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
