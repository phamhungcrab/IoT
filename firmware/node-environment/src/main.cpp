#include <Arduino.h>
#include <DHT.h>
#include <stdint.h>

#include "command_guard.h"
#include "dht_arduino_driver.h"
#include "node_automation.h"
#include "node_profile.h"
#include "temp_humidity_sensor.h"
#include "utc_time.h"

namespace {

#if defined(NODE_ENV_SIM)
constexpr uint8_t kAdafruitDhtType = DHT22;
constexpr node_env::DhtSensorKind kCompileTimeDhtKind = node_env::DhtSensorKind::DHT22;
#elif defined(NODE_ENV_REAL)
constexpr uint8_t kAdafruitDhtType = DHT11;
constexpr node_env::DhtSensorKind kCompileTimeDhtKind = node_env::DhtSensorKind::DHT11;
#endif

node_env::AutomationController g_automation;
node_env::CommandGuard g_command_guard;
node_env::DhtArduinoDriver g_dht_driver(node_profile::kDhtDataPin, kAdafruitDhtType);
node_env::TempHumiditySensor g_temp_hum_sensor(node_env::TempHumidityConfig{
    kCompileTimeDhtKind,
    node_profile::kDhtSampleIntervalMs,
    node_profile::kDhtStaleTimeoutMs,
});

uint32_t g_last_heartbeat_ms = 0;
uint32_t g_heartbeat_seq = 0;
bool g_has_logged_sensor = false;
uint32_t g_last_sensor_log_ms = 0;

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

    Serial.print(F("dht_driver: sensor="));
    Serial.print(node_env::TempHumiditySensor::sensorKindToString(kCompileTimeDhtKind));
    Serial.print(F(" sim="));
    Serial.print(node_profile::kDhtIsSimulation ? F("true") : F("false"));
    Serial.print(F(" gpio="));
    Serial.print(node_profile::kDhtDataPin);
    Serial.print(F(" interval_ms="));
    Serial.print(g_temp_hum_sensor.config().sample_interval_ms);
    Serial.print(F(" stale_ms="));
    Serial.println(g_temp_hum_sensor.config().stale_timeout_ms);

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
    Serial.println(F("status=baseline_ready loop_mode=non_blocking_scheduler"));
    Serial.println(F("========================================"));
}

void logSensorStatus(uint32_t now_ms, const node_env::TempHumidityReading& reading) {
    const node_env::AutomationState& auto_state = g_automation.state();

    Serial.print(F("[sensor] type="));
    Serial.print(node_env::TempHumiditySensor::sensorKindToString(reading.sensor_kind));
    Serial.print(F(" sim="));
    Serial.print(node_profile::kDhtIsSimulation ? F("true") : F("false"));
    Serial.print(F(" gpio="));
    Serial.print(node_profile::kDhtDataPin);
    Serial.print(F(" status="));
    Serial.print(node_env::TempHumiditySensor::statusToString(reading.status));

    if (reading.valid) {
        Serial.print(F(" temp_c="));
        Serial.print(reading.temperature_c, 1);
        Serial.print(F(" humidity_pct="));
        Serial.print(reading.humidity_pct, 1);
    } else {
        Serial.print(F(" error="));
        Serial.print(node_env::TempHumiditySensor::errorToString(reading.error));
        Serial.print(F(" failures="));
        Serial.print(static_cast<unsigned long>(reading.consecutive_failures));
        Serial.print(F(" temp_c=NA humidity_pct=NA"));
    }

    Serial.print(F(" fan="));
    Serial.print(auto_state.fan_on ? 1 : 0);
    Serial.print(F(" health="));
    Serial.print(node_env::AutomationController::healthToString(auto_state.sensor_health));
    Serial.print(F(" uptime_ms="));
    Serial.println(now_ms);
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
    Serial.print(F(" health="));
    Serial.print(node_env::AutomationController::healthToString(auto_state.sensor_health));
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
    g_dht_driver.begin();
    logBootBanner();
    g_last_heartbeat_ms = millis();
}

void loop() {
    const uint32_t now_ms = millis();

    const node_env::DhtPollOutcome poll_outcome = g_temp_hum_sensor.poll(now_ms, g_dht_driver);
    if (poll_outcome.attempted || poll_outcome.status_changed) {
        node_env::SensorReading auto_reading{};
        auto_reading.temperature_c = poll_outcome.reading.temperature_c;
        auto_reading.temperature_valid = poll_outcome.reading.valid;
        auto_reading.light_lux = 0.0f;
        auto_reading.light_lux_valid = false;  // Light sensor (BH1750/LDR) is not integrated yet.
        g_automation.evaluateSensors(auto_reading);

        if (node_env::TempHumiditySensor::shouldEmitSerialLog(
                g_has_logged_sensor, now_ms, g_last_sensor_log_ms, poll_outcome.status_changed,
                node_profile::kSensorLogIntervalMs, node_profile::kDhtSampleIntervalMs)) {
            logSensorStatus(now_ms, poll_outcome.reading);
            g_has_logged_sensor = true;
            g_last_sensor_log_ms = now_ms;
        }
    }

    // Unsigned delta preserves correctness across the 32-bit millis() rollover.
    if (now_ms - g_last_heartbeat_ms >= node_profile::kHeartbeatIntervalMs) {
        g_last_heartbeat_ms = now_ms;
        logHeartbeat(now_ms);
    }
}
