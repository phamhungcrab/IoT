#include "nvs_credential_store.h"

#include <Preferences.h>
#include <string.h>

namespace tb_auth {

bool NvsCredentialStore::load(char* out_device_name,
                                size_t device_name_size,
                                char* out_access_token,
                                size_t access_token_size) {
    if (out_device_name != nullptr && device_name_size > 0U) {
        out_device_name[0] = '\0';
    }
    if (out_access_token != nullptr && access_token_size > 0U) {
        out_access_token[0] = '\0';
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, true)) {
        return false;
    }

    if (out_device_name != nullptr && device_name_size > 0U) {
        prefs.getString(kKeyDeviceName, out_device_name, device_name_size);
        out_device_name[device_name_size - 1U] = '\0';
    }

    size_t token_len = 0U;
    if (out_access_token != nullptr && access_token_size > 0U) {
        token_len = prefs.getString(kKeyAccessToken, out_access_token, access_token_size);
        out_access_token[access_token_size - 1U] = '\0';
    }

    prefs.end();
    return (token_len > 0U) && (out_access_token != nullptr && out_access_token[0] != '\0');
}

bool NvsCredentialStore::save(const char* device_name, const char* access_token) {
    if (access_token == nullptr || access_token[0] == '\0') {
        return false;
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }

    bool ok = true;
    if (device_name != nullptr && device_name[0] != '\0') {
        ok = (prefs.putString(kKeyDeviceName, device_name) > 0U);
    } else {
        prefs.remove(kKeyDeviceName);
    }

    if (ok) {
        ok = (prefs.putString(kKeyAccessToken, access_token) > 0U);
    }

    prefs.end();
    return ok;
}

bool NvsCredentialStore::clear() {
    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }
    const bool ok = prefs.clear();
    prefs.end();
    return ok;
}

bool NvsCredentialStore::loadRuntimeConfig(RuntimeNetworkConfig* out_cfg) const {
    if (out_cfg == nullptr) {
        return false;
    }
    *out_cfg = RuntimeNetworkConfig{};

    Preferences prefs;
    if (!prefs.begin(kNamespace, true)) {
        return false;
    }

    prefs.getString(kKeyDeviceName, out_cfg->device_name, sizeof(out_cfg->device_name));
    out_cfg->device_name[sizeof(out_cfg->device_name) - 1U] = '\0';

    prefs.getString(kKeyAccessToken, out_cfg->access_token, sizeof(out_cfg->access_token));
    out_cfg->access_token[sizeof(out_cfg->access_token) - 1U] = '\0';

    prefs.getString(kKeyWifiSsid, out_cfg->wifi_ssid, sizeof(out_cfg->wifi_ssid));
    out_cfg->wifi_ssid[sizeof(out_cfg->wifi_ssid) - 1U] = '\0';

    prefs.getString(kKeyWifiPassword, out_cfg->wifi_password, sizeof(out_cfg->wifi_password));
    out_cfg->wifi_password[sizeof(out_cfg->wifi_password) - 1U] = '\0';

    prefs.getString(kKeyMqttHost, out_cfg->mqtt_host, sizeof(out_cfg->mqtt_host));
    out_cfg->mqtt_host[sizeof(out_cfg->mqtt_host) - 1U] = '\0';

    out_cfg->mqtt_port = prefs.getUShort(kKeyMqttPort, 0U);

    prefs.end();
    return out_cfg->hasAccessToken() || out_cfg->hasWifiSsid() || out_cfg->hasMqttHost() ||
           (out_cfg->mqtt_port > 0U);
}

bool NvsCredentialStore::saveNetworkConfig(const RuntimeNetworkConfig& cfg) {
    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }

    bool ok = true;
    if (cfg.hasWifiSsid()) {
        ok = (prefs.putString(kKeyWifiSsid, cfg.wifi_ssid) > 0U);
        if (ok) {
            // Empty password is valid for open Wi-Fi networks.
            const size_t expected_len = strlen(cfg.wifi_password);
            const size_t written = prefs.putString(kKeyWifiPassword, cfg.wifi_password);
            ok = (expected_len == 0U) || (written > 0U);
        }
    }
    if (ok && cfg.hasMqttHost()) {
        ok = (prefs.putString(kKeyMqttHost, cfg.mqtt_host) > 0U);
    }
    if (ok && cfg.mqtt_port > 0U) {
        ok = (prefs.putUShort(kKeyMqttPort, cfg.mqtt_port) > 0U);
    }

    prefs.end();
    return ok;
}

}  // namespace tb_auth
