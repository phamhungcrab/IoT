#include <Arduino.h>
#include <DHT.h>
#include <stdint.h>

#include "ble_provisioning_server.h"
#include "command_guard.h"
#include "dht_arduino_driver.h"
#include "gpio_arduino_sink.h"
#include "light_arduino_driver.h"
#include "light_sensor.h"
#include "node_actuators.h"
#include "node_automation.h"
#include "node_profile.h"
#include "nvs_credential_store.h"
#include "ota_esp32.h"
#include "tb_provisioning.h"
#include "temp_humidity_sensor.h"
#include "thingsboard_client.h"
#include "utc_time.h"
#include "wifi_arduino_adapter.h"
#include "wifi_connection_manager.h"

namespace {

#if defined(NODE_ENV_SIM)
constexpr uint8_t kAdafruitDhtType = DHT22;
constexpr node_env::DhtSensorKind kCompileTimeDhtKind = node_env::DhtSensorKind::DHT22;
constexpr node_env::LightSensorKind kCompileTimeLightKind = node_env::LightSensorKind::LDR_ADC_SIM;
constexpr const char* kFanOutputRole = "sim_fan_indicator_led";
#elif defined(NODE_ENV_REAL)
constexpr uint8_t kAdafruitDhtType = DHT11;
constexpr node_env::DhtSensorKind kCompileTimeDhtKind = node_env::DhtSensorKind::DHT11;
constexpr node_env::LightSensorKind kCompileTimeLightKind = node_env::LightSensorKind::BH1750;
constexpr const char* kFanOutputRole = "mosfet_gate_driver_5v_fan";
#endif

constexpr node_env::ActuatorPolarity kActuatorPolarity =
    node_profile::kActuatorActiveHigh ? node_env::ActuatorPolarity::ACTIVE_HIGH
                                      : node_env::ActuatorPolarity::ACTIVE_LOW;

node_env::AutomationController g_automation;
node_env::CommandGuard g_command_guard;
node_env::ArduinoGpioSink g_gpio_sink;
node_env::NodeActuatorSync g_actuator_sync(node_env::ActuatorPinConfig{
    node_profile::kLampGpioPin,
    node_profile::kFanGpioPin,
    kActuatorPolarity,
    kActuatorPolarity,
});
node_env::DhtArduinoDriver g_dht_driver(node_profile::kDhtDataPin, kAdafruitDhtType);
node_env::TempHumiditySensor g_temp_hum_sensor(node_env::TempHumidityConfig{
    kCompileTimeDhtKind,
    node_profile::kDhtSampleIntervalMs,
    node_profile::kDhtStaleTimeoutMs,
});

#if defined(NODE_ENV_SIM)
node_env::LdrAdcArduinoDriver g_light_driver(node_profile::kLdrAdcPin,
                                             node_profile::kLightMaxValidLux);
#elif defined(NODE_ENV_REAL)
node_env::Bh1750ArduinoDriver g_light_driver(node_profile::kBh1750SdaPin,
                                             node_profile::kBh1750SclPin,
                                             node_profile::kBh1750I2cAddress);
#endif
node_env::LightSensor g_light_sensor(node_env::LightSensorConfig{
    kCompileTimeLightKind,
    node_profile::kLightSampleIntervalMs,
    node_profile::kLightStaleTimeoutMs,
    node_profile::kLightMaxValidLux,
});
node_env::ArduinoWiFiAdapter g_wifi_adapter;
node_env::WiFiConnectionManager g_wifi_manager(
    node_env::ArduinoWiFiAdapter::defaultConfigFromProfile());
node_env::ThingsBoardClient g_tb_client;
ota_esp32::EspBootGuard g_boot_guard;
tb_auth::FactoryResetDetector g_factory_reset(node_profile::kFactoryResetHoldMs);
ble_prov::BleProvisioningServer g_ble_server;

void preOtaRebootSafeOff(void* /*ctx*/) {
    g_actuator_sync.beginSafeOff(g_gpio_sink);
}

/// Non-blocking active-LOW push-button debouncer using unsigned millis() delta.
struct DebouncedButton {
    uint8_t pin;
    bool last_raw_pressed = false;
    bool stable_pressed = false;
    uint32_t last_change_ms = 0;

    void begin() const {
        pinMode(pin, INPUT_PULLUP);
    }

    bool pollPressedEdge(uint32_t now_ms, uint32_t debounce_ms) {
        const bool raw_pressed = (digitalRead(pin) == LOW);
        if (raw_pressed != last_raw_pressed) {
            last_raw_pressed = raw_pressed;
            last_change_ms = now_ms;
        }
        if ((now_ms - last_change_ms) >= debounce_ms && raw_pressed != stable_pressed) {
            stable_pressed = raw_pressed;
            if (stable_pressed) {
                return true;
            }
        }
        return false;
    }
};

DebouncedButton g_lamp_button{node_profile::kLampButtonPin};
DebouncedButton g_fan_button{node_profile::kFanButtonPin};

bool applyBleConfigCallback(const char* json, size_t len, void* ctx) {
    auto* tb = static_cast<node_env::ThingsBoardClient*>(ctx);
    if (tb == nullptr) {
        return false;
    }
    tb_auth::RuntimeNetworkConfig parsed{};
    if (!tb_auth::parseRuntimeConfigJson(json, len, &parsed)) {
        return false;
    }
#if defined(NODE_ENV_REAL)
    if (!parsed.hasWifiSsid()) {
        tb_auth::RuntimeNetworkConfig existing{};
        tb->loadSavedRuntimeConfig(&existing);
        if (!existing.hasWifiSsid()) {
            return false;
        }
    }
#endif
    return tb->applyRuntimeConfigJson(json, len);
}

bool g_light_begin_ok = false;
bool g_wifi_loaded_from_nvs = false;
uint32_t g_last_heartbeat_ms = 0;
uint32_t g_heartbeat_seq = 0;
bool g_has_logged_dht = false;
uint32_t g_last_dht_log_ms = 0;
bool g_has_logged_light = false;
uint32_t g_last_light_log_ms = 0;
bool g_has_logged_wifi = false;
bool g_wifi_log_pending = false;
uint32_t g_last_wifi_log_ms = 0;
constexpr uint8_t kStatusLedPin = 2U;  // Onboard LED2 (GPIO 2), kept OFF during normal operation

void logBootBanner() {
    const node_env::AutomationState& auto_state = g_automation.state();
    const node_env::ActuatorOutputs& act_out = g_actuator_sync.outputs();

    Serial.println();
    Serial.println(F("========================================"));
    Serial.print(F("node_id="));
    Serial.print(node_profile::kNodeId);
    Serial.print(F(" role="));
    Serial.print(node_profile::kNodeRole);
    Serial.print(F(" env="));
    Serial.print(node_profile::kBuildEnvName);
    Serial.print(F(" fw="));
    Serial.print(node_profile::kFirmwareTitle);
    Serial.print(F("@"));
    Serial.println(node_profile::kFirmwareVersion);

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

    Serial.print(F("light_driver: sensor="));
    Serial.print(node_env::LightSensor::sensorKindToString(kCompileTimeLightKind));
    Serial.print(F(" sim_estimate="));
    Serial.print(node_profile::kLightIsSimulation ? F("true") : F("false"));
#if defined(NODE_ENV_SIM)
    Serial.print(F(" adc_gpio="));
    Serial.print(node_profile::kLdrAdcPin);
#elif defined(NODE_ENV_REAL)
    Serial.print(F(" sda="));
    Serial.print(node_profile::kBh1750SdaPin);
    Serial.print(F(" scl="));
    Serial.print(node_profile::kBh1750SclPin);
    Serial.print(F(" i2c_addr=0x"));
    Serial.print(node_profile::kBh1750I2cAddress, HEX);
    Serial.print(F(" init_ok="));
    Serial.print(g_light_begin_ok ? F("true") : F("false"));
#endif
    Serial.print(F(" interval_ms="));
    Serial.print(g_light_sensor.config().sample_interval_ms);
    Serial.print(F(" stale_ms="));
    Serial.println(g_light_sensor.config().stale_timeout_ms);

    Serial.print(F("actuators: lamp_gpio="));
    Serial.print(g_actuator_sync.config().lamp_pin);
    Serial.print(F(" fan_gpio="));
    Serial.print(g_actuator_sync.config().fan_pin);
    Serial.print(F(" fan_role="));
    Serial.print(kFanOutputRole);
    Serial.print(F(" polarity="));
    Serial.print(node_env::NodeActuatorSync::polarityToString(kActuatorPolarity));
    Serial.print(F(" safe_boot_init="));
    Serial.print(act_out.initialized ? F("true") : F("false"));
    Serial.print(F(" lamp_level="));
    Serial.print(act_out.lamp_level_high ? F("HIGH") : F("LOW"));
    Serial.print(F(" fan_level="));
    Serial.println(act_out.fan_level_high ? F("HIGH") : F("LOW"));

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

    const node_env::WiFiStatusSnapshot& wifi_snap = g_wifi_manager.snapshot();
    Serial.print(F("wifi_sta: config_source="));
#if defined(NODE_ENV_REAL)
    if (g_wifi_loaded_from_nvs) {
        Serial.print(F("real_nvs"));
    } else {
        Serial.print(wifi_snap.configured ? "real_secrets_h" : node_profile::kWifiConfigSource);
    }
#else
    Serial.print(node_profile::kWifiConfigSource);
#endif
    Serial.print(F(" configured="));
    Serial.print(wifi_snap.configured ? F("true") : F("false"));
    Serial.print(F(" state="));
    Serial.print(node_env::WiFiConnectionManager::stateToString(wifi_snap.state));
    Serial.print(F(" channel="));
    Serial.print(node_profile::kWifiChannel);
    Serial.print(F(" timeout_ms="));
    Serial.print(node_profile::kWifiConnectTimeoutMs);
    Serial.print(F(" backoff_ms="));
    Serial.print(node_profile::kWifiBackoffInitialMs);
    Serial.print(F(".."));
    Serial.print(node_profile::kWifiBackoffMaxMs);
    Serial.print(F(" mqtt_transport=thingsboard_v1 server="));
    Serial.print(g_tb_client.effectiveMqttHost());
    Serial.print(F(":"));
    Serial.print(g_tb_client.effectiveMqttPort());
    Serial.print(F(" tls="));
    Serial.println(g_tb_client.effectiveUseTls() ? F("true") : F("false"));

    Serial.print(F("cpu_freq_mhz="));
    Serial.print(getCpuFrequencyMhz());
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
    Serial.println(F("status=baseline_ready loop_mode=non_blocking_scheduler"));
    Serial.println(F("========================================"));
}

void logDhtStatus(uint32_t now_ms, const node_env::TempHumidityReading& reading) {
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

void logLightStatus(uint32_t now_ms, const node_env::LightReading& reading) {
    const node_env::AutomationState& auto_state = g_automation.state();

    Serial.print(F("[light] type="));
    Serial.print(node_env::LightSensor::sensorKindToString(reading.sensor_kind));
    Serial.print(F(" sim_estimate="));
    Serial.print(reading.is_simulated_estimate ? F("true") : F("false"));
    Serial.print(F(" status="));
    Serial.print(node_env::LightSensor::statusToString(reading.status));

    if (reading.valid) {
        Serial.print(F(" lux="));
        Serial.print(reading.lux, 1);
    } else {
        Serial.print(F(" error="));
        Serial.print(node_env::LightSensor::errorToString(reading.error));
        Serial.print(F(" failures="));
        Serial.print(static_cast<unsigned long>(reading.consecutive_failures));
        Serial.print(F(" lux=NA"));
    }

    Serial.print(F(" lamp="));
    Serial.print(auto_state.lamp_on ? 1 : 0);
    Serial.print(F(" health="));
    Serial.print(node_env::AutomationController::healthToString(auto_state.sensor_health));
    Serial.print(F(" uptime_ms="));
    Serial.println(now_ms);
}

void logActuatorTransition(uint32_t now_ms, const node_env::ActuatorSyncOutcome& outcome) {
    const node_env::AutomationState& auto_state = g_automation.state();

    Serial.print(F("[actuator] mode="));
    Serial.print(node_env::AutomationController::modeToString(auto_state.mode));
    Serial.print(F(" lamp_gpio="));
    Serial.print(g_actuator_sync.config().lamp_pin);
    Serial.print(F(" lamp="));
    Serial.print(outcome.outputs.lamp_on ? 1 : 0);
    Serial.print(F(" fan_gpio="));
    Serial.print(g_actuator_sync.config().fan_pin);
    Serial.print(F(" fan="));
    Serial.print(outcome.outputs.fan_on ? 1 : 0);
    Serial.print(F(" health="));
    Serial.print(node_env::AutomationController::healthToString(auto_state.sensor_health));
    Serial.print(F(" uptime_ms="));
    Serial.println(now_ms);
}

void logWiFiStatus(uint32_t now_ms, const node_env::WiFiStatusSnapshot& snap) {
    Serial.print(F("[wifi] state="));
    Serial.print(node_env::WiFiConnectionManager::stateToString(snap.state));
    Serial.print(F(" err="));
    Serial.print(node_env::WiFiConnectionManager::errorToString(snap.last_error));
    Serial.print(F(" connected="));
    Serial.print(snap.connected ? 1 : 0);
    Serial.print(F(" has_ip="));
    Serial.print(snap.has_valid_ip ? 1 : 0);
    Serial.print(F(" rssi_dbm="));
    Serial.print(static_cast<int>(snap.rssi_dbm));
    Serial.print(F(" attempts="));
    Serial.print(static_cast<unsigned long>(snap.connect_attempts));
    Serial.print(F(" failures="));
    Serial.print(static_cast<unsigned long>(snap.connect_failures));
    Serial.print(F(" backoff_ms="));
    Serial.print(static_cast<unsigned long>(snap.current_backoff_ms));
    Serial.print(F(" uptime_ms="));
    Serial.println(now_ms);
}

void logHeartbeat(uint32_t now_ms) {
    const node_env::AutomationState& auto_state = g_automation.state();
    const node_env::WiFiStatusSnapshot& wifi_snap = g_wifi_manager.snapshot();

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
    Serial.print(F(" wifi_state="));
    Serial.print(node_env::WiFiConnectionManager::stateToString(wifi_snap.state));
    Serial.print(F(" wifi_connected="));
    Serial.print(wifi_snap.connected ? 1 : 0);
    Serial.print(F(" wifi_has_ip="));
    Serial.print(wifi_snap.has_valid_ip ? 1 : 0);
    Serial.print(F(" mqtt_online="));
    Serial.print(g_tb_client.isConnected() ? 1 : 0);
    Serial.print(F(" tb_telemetry_sent="));
    Serial.print(g_tb_client.stats().telemetry_sent_count);
    Serial.print(F(" tb_rpc_applied="));
    Serial.print(g_tb_client.stats().rpc_applied_count);
    Serial.print(F(" seq="));
    Serial.print(g_heartbeat_seq);
    Serial.print(F(" uptime_ms="));
    Serial.print(now_ms);
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
}

}  // namespace

void setup() {
    g_actuator_sync.beginSafeOff(g_gpio_sink);
    Serial.begin(node_profile::kSerialBaudRate);
    g_boot_guard.begin(node_profile::kFirmwareVersion);
    ota_esp32::EspOtaWatchdog::begin();
    pinMode(kStatusLedPin, OUTPUT);
    digitalWrite(kStatusLedPin, LOW);
    pinMode(node_profile::kFactoryResetButtonPin, INPUT_PULLUP);
    g_lamp_button.begin();
    g_fan_button.begin();
    g_dht_driver.begin();
    g_light_begin_ok = g_light_driver.begin();

    tb_auth::NvsCredentialStore nvs_store;
    tb_auth::RuntimeNetworkConfig runtime_cfg{};
    nvs_store.loadRuntimeConfig(&runtime_cfg);
    g_wifi_loaded_from_nvs = runtime_cfg.hasWifiSsid();
    g_wifi_manager.configure(
        node_env::ArduinoWiFiAdapter::configFromRuntimeOrProfile(&runtime_cfg));
    g_wifi_manager.begin(g_wifi_adapter);

    g_tb_client.setBootGuard(&g_boot_guard);
    g_tb_client.setPreRebootCallback(preOtaRebootSafeOff, nullptr);
    g_tb_client.begin();
    g_tb_client.loadPersistedThresholds(g_automation);
#if defined(NODE_ENV_REAL)
    if (!g_wifi_manager.isConfigured() ||
        g_tb_client.authPhase() != tb_auth::AuthPhase::READY_OPERATIONAL) {
        g_ble_server.begin(g_tb_client.pkiSigner());
    }
#endif
    logBootBanner();
    g_last_heartbeat_ms = millis();
}

void loop() {
    const uint32_t now_ms = millis();

    if (g_factory_reset.update(now_ms, digitalRead(node_profile::kFactoryResetButtonPin) == LOW)) {
        Serial.println(F("[factory_reset] BOOT held 3000ms; clearing NVS credentials and restarting..."));
        g_ble_server.stopAndDeinit();
        g_tb_client.resetProvisionedCredentials();
        g_wifi_manager.requestDisconnect(g_wifi_adapter);
        Serial.flush();
        ESP.restart();
    }

    const node_env::WiFiStepOutcome wifi_outcome = g_wifi_manager.tick(now_ms, g_wifi_adapter);
    if (wifi_outcome.state_changed) {
        g_wifi_log_pending = true;
    }
    if (wifi_outcome.current_state != node_env::WiFiState::UNCONFIGURED &&
        g_wifi_log_pending &&
        node_env::WiFiConnectionManager::shouldEmitSerialLog(
            g_has_logged_wifi, now_ms, g_last_wifi_log_ms, true,
            node_profile::kWifiLogIntervalMs)) {
        logWiFiStatus(now_ms, wifi_outcome.snapshot);
        g_has_logged_wifi = true;
        g_last_wifi_log_ms = now_ms;
        g_wifi_log_pending = false;
    }

    const node_env::DhtPollOutcome dht_outcome = g_temp_hum_sensor.poll(now_ms, g_dht_driver);
    const node_env::LightPollOutcome light_outcome = g_light_sensor.poll(now_ms, g_light_driver);

    if (dht_outcome.attempted || dht_outcome.status_changed ||
        light_outcome.attempted || light_outcome.status_changed) {
        node_env::SensorReading auto_reading{};
        auto_reading.temperature_c = dht_outcome.reading.temperature_c;
        auto_reading.temperature_valid = dht_outcome.reading.valid;
        auto_reading.light_lux = light_outcome.reading.lux;
        auto_reading.light_lux_valid = light_outcome.reading.valid;
        g_automation.evaluateSensors(auto_reading);

        if ((dht_outcome.attempted || dht_outcome.status_changed) &&
            node_env::TempHumiditySensor::shouldEmitSerialLog(
                g_has_logged_dht, now_ms, g_last_dht_log_ms, dht_outcome.status_changed,
                node_profile::kSensorLogIntervalMs, node_profile::kDhtSampleIntervalMs)) {
            logDhtStatus(now_ms, dht_outcome.reading);
            g_has_logged_dht = true;
            g_last_dht_log_ms = now_ms;
        }

        if ((light_outcome.attempted || light_outcome.status_changed) &&
            node_env::TempHumiditySensor::shouldEmitSerialLog(
                g_has_logged_light, now_ms, g_last_light_log_ms, light_outcome.status_changed,
                node_profile::kSensorLogIntervalMs, node_profile::kLightSampleIntervalMs)) {
            logLightStatus(now_ms, light_outcome.reading);
            g_has_logged_light = true;
            g_last_light_log_ms = now_ms;
        }
    }

    if (g_lamp_button.pollPressedEdge(now_ms, node_profile::kButtonDebounceMs)) {
        const bool next_lamp = !g_automation.state().lamp_on;
        g_automation.setLampManual(next_lamp);
        Serial.print(F("[button] lamp_toggle -> lamp="));
        Serial.println(next_lamp ? 1 : 0);
    }

    if (g_fan_button.pollPressedEdge(now_ms, node_profile::kButtonDebounceMs)) {
        const bool next_fan = !g_automation.state().fan_on;
        g_automation.setFanManual(next_fan);
        Serial.print(F("[button] fan_toggle -> fan="));
        Serial.println(next_fan ? 1 : 0);
    }

    const node_env::ActuatorSyncOutcome act_outcome =
        g_actuator_sync.sync(g_automation.state(), g_gpio_sink);
    if (act_outcome.changed) {
        logActuatorTransition(now_ms, act_outcome);
    }

    // ThingsBoard MQTT non-blocking tick
    node_env::TelemetrySnapshot telemetry_snap{};
    telemetry_snap.temperature_c = g_temp_hum_sensor.reading().temperature_c;
    telemetry_snap.humidity_pct = g_temp_hum_sensor.reading().humidity_pct;
    telemetry_snap.temp_hum_valid = g_temp_hum_sensor.reading().valid;
    telemetry_snap.light_lux = g_light_sensor.reading().lux;
    telemetry_snap.light_valid = g_light_sensor.reading().valid;

    const bool wifi_online = wifi_outcome.snapshot.connected && wifi_outcome.snapshot.has_valid_ip;
    g_tb_client.tick(now_ms, wifi_online, g_automation, telemetry_snap, act_outcome.changed);

    if (g_ble_server.isActive()) {
        g_ble_server.tick(
            now_ms, g_tb_client.mutablePkiSigner(), applyBleConfigCallback, &g_tb_client);
    }

    tb_auth::RuntimeNetworkConfig new_wifi_cfg{};
    if (g_tb_client.consumePendingWifiReconfig(&new_wifi_cfg)) {
        g_ble_server.stopAndDeinit();
        g_wifi_loaded_from_nvs = true;
        g_wifi_manager.requestDisconnect(g_wifi_adapter);
        g_wifi_manager.configure(
            node_env::ArduinoWiFiAdapter::configFromRuntimeOrProfile(&new_wifi_cfg));
        g_wifi_manager.begin(g_wifi_adapter);
        g_wifi_log_pending = true;
    }

    // If an incoming RPC command updated automation state during tick(), immediately drive actuators
    const node_env::ActuatorSyncOutcome post_rpc_outcome =
        g_actuator_sync.sync(g_automation.state(), g_gpio_sink);
    if (post_rpc_outcome.changed) {
        logActuatorTransition(now_ms, post_rpc_outcome);
    }

    // Unsigned delta preserves correctness across the 32-bit millis() rollover.
    if (now_ms - g_last_heartbeat_ms >= node_profile::kHeartbeatIntervalMs) {
        g_last_heartbeat_ms = now_ms;
        logHeartbeat(now_ms);
    }

    ota_esp32::EspOtaWatchdog::feed();
}
