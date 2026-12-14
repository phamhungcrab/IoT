#include "nvs_threshold_store.h"

#include <Preferences.h>
#include <cmath>

namespace node_env {

namespace {

bool nearlyEqual(float a, float b) {
    return std::fabs(a - b) < 0.0001f;
}

}  // namespace

bool NvsThresholdStore::load(AutomationThresholds* out_thresholds) {
    if (out_thresholds == nullptr) {
        return false;
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, true)) {
        return false;
    }

    const uint32_t ver = prefs.getUInt(kKeyVersion, 0UL);
    if (ver != kSchemaVersion) {
        prefs.end();
        return false;
    }

    AutomationThresholds loaded;
    loaded.light_on_lux = prefs.getFloat(kKeyLightOnLux, loaded.light_on_lux);
    loaded.light_off_lux = prefs.getFloat(kKeyLightOffLux, loaded.light_off_lux);
    loaded.fan_on_temp_c = prefs.getFloat(kKeyFanOnTempC, loaded.fan_on_temp_c);
    loaded.fan_off_temp_c = prefs.getFloat(kKeyFanOffTempC, loaded.fan_off_temp_c);
    prefs.end();

    if (!AutomationController::isValidThresholds(loaded)) {
        return false;
    }

    *out_thresholds = loaded;
    return true;
}

bool NvsThresholdStore::save(const AutomationThresholds& thresholds) {
    if (!AutomationController::isValidThresholds(thresholds)) {
        return false;
    }

    AutomationThresholds existing;
    if (load(&existing) &&
        nearlyEqual(existing.light_on_lux, thresholds.light_on_lux) &&
        nearlyEqual(existing.light_off_lux, thresholds.light_off_lux) &&
        nearlyEqual(existing.fan_on_temp_c, thresholds.fan_on_temp_c) &&
        nearlyEqual(existing.fan_off_temp_c, thresholds.fan_off_temp_c)) {
        return true;
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }

    bool ok = true;
    ok = ok && (prefs.putFloat(kKeyLightOnLux, thresholds.light_on_lux) == sizeof(float));
    ok = ok && (prefs.putFloat(kKeyLightOffLux, thresholds.light_off_lux) == sizeof(float));
    ok = ok && (prefs.putFloat(kKeyFanOnTempC, thresholds.fan_on_temp_c) == sizeof(float));
    ok = ok && (prefs.putFloat(kKeyFanOffTempC, thresholds.fan_off_temp_c) == sizeof(float));
    if (ok) {
        ok = (prefs.putUInt(kKeyVersion, kSchemaVersion) == sizeof(uint32_t));
    }
    prefs.end();
    return ok;
}

}  // namespace node_env
