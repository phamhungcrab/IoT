#pragma once

#include <stdint.h>

#include "node_automation.h"

namespace node_env {

class NvsThresholdStore {
public:
    static constexpr const char* kNamespace = "node_cfg";
    static constexpr uint32_t kSchemaVersion = 1UL;
    static constexpr const char* kKeyVersion = "th_ver";
    static constexpr const char* kKeyLightOnLux = "lux_on";
    static constexpr const char* kKeyLightOffLux = "lux_off";
    static constexpr const char* kKeyFanOnTempC = "temp_on";
    static constexpr const char* kKeyFanOffTempC = "temp_off";

    bool load(AutomationThresholds* out_thresholds);
    bool save(const AutomationThresholds& thresholds);
};

}  // namespace node_env
