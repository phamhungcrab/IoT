#include "arduino_security_inputs.h"

#include <Arduino.h>

#include "node_profile.h"

namespace node_sec_arduino {

static_assert(node_profile::kPirInputPin == 27U,
              "Node B PIR must stay on GPIO27 per firmware plan.");
static_assert(!node_profile::kReedSwitchEnabled,
              "Node B reed switch on GPIO32 is disabled per project architecture.");
static_assert(node_profile::kAlarmButtonPin == 25U,
              "Node B alarm toggle button must stay on GPIO25.");
static_assert(node_profile::kModeButtonPin == 33U,
              "Node B HOME/AWAY toggle button must stay on GPIO33.");
static_assert(node_profile::kDoorButtonPin == 32U,
              "Node B door toggle button must stay on GPIO32.");
static_assert(node_profile::kPirMotionActiveHigh,
              "Node B PIR polarity must be centralized as active-HIGH.");
static_assert(!node_profile::kAlarmButtonActiveHigh,
              "Node B alarm toggle button with INPUT_PULLUP must treat LOW as pressed.");
static_assert(node_profile::kAlarmButtonUseInternalPullup,
              "Node B alarm toggle button on GPIO25 must enable INPUT_PULLUP.");
static_assert(!node_profile::kModeButtonActiveHigh,
              "Node B HOME/AWAY toggle button with INPUT_PULLUP must treat LOW as pressed.");
static_assert(node_profile::kModeButtonUseInternalPullup,
              "Node B HOME/AWAY toggle button on GPIO33 must enable INPUT_PULLUP.");
static_assert(!node_profile::kDoorButtonActiveHigh,
              "Node B door toggle button with INPUT_PULLUP must treat LOW as pressed.");
static_assert(node_profile::kDoorButtonUseInternalPullup,
              "Node B door toggle button on GPIO32 must enable INPUT_PULLUP.");

ArduinoSecurityInputSource::ArduinoSecurityInputSource(
    const node_sec::SecurityInputPinConfig& pins)
    : pins_(pins) {}

bool ArduinoSecurityInputSource::isValidPinConfig() const {
    if (pins_.pir_pin == node_sec::SecurityInputPinConfig::kInvalidPin ||
        pins_.alarm_button_pin == node_sec::SecurityInputPinConfig::kInvalidPin ||
        pins_.mode_button_pin == node_sec::SecurityInputPinConfig::kInvalidPin ||
        pins_.door_button_pin == node_sec::SecurityInputPinConfig::kInvalidPin ||
        pins_.pir_pin == pins_.alarm_button_pin ||
        pins_.pir_pin == pins_.mode_button_pin ||
        pins_.pir_pin == pins_.door_button_pin ||
        pins_.alarm_button_pin == pins_.mode_button_pin ||
        pins_.alarm_button_pin == pins_.door_button_pin ||
        pins_.mode_button_pin == pins_.door_button_pin) {
        return false;
    }
    if ((pins_.pir_pin >= 6U && pins_.pir_pin <= 11U) ||
        (pins_.alarm_button_pin >= 6U && pins_.alarm_button_pin <= 11U) ||
        (pins_.mode_button_pin >= 6U && pins_.mode_button_pin <= 11U) ||
        (pins_.door_button_pin >= 6U && pins_.door_button_pin <= 11U)) {
        return false;
    }
    if (pins_.reed_enabled) {
        if (pins_.reed_pin == node_sec::SecurityInputPinConfig::kInvalidPin ||
            pins_.reed_pin == pins_.pir_pin ||
            pins_.reed_pin == pins_.alarm_button_pin ||
            pins_.reed_pin == pins_.mode_button_pin ||
            pins_.reed_pin == pins_.door_button_pin ||
            (pins_.reed_pin >= 6U && pins_.reed_pin <= 11U)) {
            return false;
        }
        // ESP32 GPIO34-39 are input-only without internal pull-up resistors.
        if (pins_.reed_use_internal_pullup && pins_.reed_pin >= 34U && pins_.reed_pin <= 39U) {
            return false;
        }
    }
    if (pins_.alarm_button_use_internal_pullup &&
        pins_.alarm_button_pin >= 34U && pins_.alarm_button_pin <= 39U) {
        return false;
    }
    if (pins_.mode_button_use_internal_pullup &&
        pins_.mode_button_pin >= 34U && pins_.mode_button_pin <= 39U) {
        return false;
    }
    if (pins_.door_button_use_internal_pullup &&
        pins_.door_button_pin >= 34U && pins_.door_button_pin <= 39U) {
        return false;
    }
    return true;
}

bool ArduinoSecurityInputSource::begin() {
    if (!isValidPinConfig()) {
        initialized_ = false;
        return false;
    }

    // Configure GPIO27 INPUT and GPIO25/GPIO33/GPIO32 INPUT_PULLUP strictly before any read.
    // GPIO32 is used by the door toggle button while reed_enabled remains false.
    pinMode(pins_.pir_pin, INPUT);
    if (pins_.reed_enabled) {
        pinMode(pins_.reed_pin, pins_.reed_use_internal_pullup ? INPUT_PULLUP : INPUT);
    }
    pinMode(pins_.alarm_button_pin,
            pins_.alarm_button_use_internal_pullup ? INPUT_PULLUP : INPUT);
    pinMode(pins_.mode_button_pin,
            pins_.mode_button_use_internal_pullup ? INPUT_PULLUP : INPUT);
    pinMode(pins_.door_button_pin,
            pins_.door_button_use_internal_pullup ? INPUT_PULLUP : INPUT);
    initialized_ = true;
    return true;
}

node_sec::RawSecurityInputSample ArduinoSecurityInputSource::readInputs() {
    node_sec::RawSecurityInputSample sample;
    if (!initialized_) {
        return sample;
    }

    sample.pir_level_high = (digitalRead(pins_.pir_pin) == HIGH);
    sample.has_reed_switch = pins_.reed_enabled;
    sample.reed_level_high = pins_.reed_enabled ? (digitalRead(pins_.reed_pin) == HIGH) : false;
    sample.alarm_button_level_high = (digitalRead(pins_.alarm_button_pin) == HIGH);
    sample.has_alarm_button = true;
    sample.mode_button_level_high = (digitalRead(pins_.mode_button_pin) == HIGH);
    sample.has_mode_button = true;
    sample.door_button_level_high = (digitalRead(pins_.door_button_pin) == HIGH);
    sample.has_door_button = true;
    sample.valid = true;
    return sample;
}

node_sec::SecurityInputPinConfig ArduinoSecurityInputSource::defaultPinConfigFromProfile() {
    node_sec::SecurityInputPinConfig cfg;
    cfg.pir_pin = node_profile::kPirInputPin;
    cfg.reed_enabled = node_profile::kReedSwitchEnabled;
    cfg.reed_pin = node_profile::kReedSwitchEnabled ? node_profile::kReedSwitchInputPin
                                                    : node_sec::SecurityInputPinConfig::kInvalidPin;
    cfg.alarm_button_pin = node_profile::kAlarmButtonPin;
    cfg.mode_button_pin = node_profile::kModeButtonPin;
    cfg.door_button_pin = node_profile::kDoorButtonPin;
    cfg.reed_use_internal_pullup = node_profile::kReedUseInternalPullup;
    cfg.alarm_button_use_internal_pullup = node_profile::kAlarmButtonUseInternalPullup;
    cfg.mode_button_use_internal_pullup = node_profile::kModeButtonUseInternalPullup;
    cfg.door_button_use_internal_pullup = node_profile::kDoorButtonUseInternalPullup;
    return cfg;
}

node_sec::SecurityInputSamplerConfig
ArduinoSecurityInputSource::defaultSamplerConfigFromProfile() {
    node_sec::SecurityInputSamplerConfig cfg;
    cfg.polarity.pir_motion_active_high = node_profile::kPirMotionActiveHigh;
    cfg.polarity.reed_door_open_high = node_profile::kReedDoorOpenHigh;
    cfg.polarity.alarm_button_active_high = node_profile::kAlarmButtonActiveHigh;
    cfg.polarity.mode_button_active_high = node_profile::kModeButtonActiveHigh;
    cfg.polarity.door_button_active_high = node_profile::kDoorButtonActiveHigh;
    cfg.sample_interval_ms = node_profile::kInputSampleIntervalMs;
    return cfg;
}

}  // namespace node_sec_arduino
