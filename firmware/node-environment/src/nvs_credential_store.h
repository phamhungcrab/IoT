#pragma once

#include "tb_provisioning.h"

namespace tb_auth {

class NvsCredentialStore final : public ICredentialStore {
public:
    static constexpr const char* kNamespace = "tb_auth";
    static constexpr const char* kKeyDeviceName = "dev_name";
    static constexpr const char* kKeyAccessToken = "acc_tok";
    static constexpr const char* kKeyWifiSsid = "wifi_ssid";
    static constexpr const char* kKeyWifiPassword = "wifi_pass";
    static constexpr const char* kKeyMqttHost = "mqtt_host";
    static constexpr const char* kKeyMqttPort = "mqtt_port";

    bool load(char* out_device_name,
              size_t device_name_size,
              char* out_access_token,
              size_t access_token_size) override;

    bool save(const char* device_name, const char* access_token) override;

    bool clear() override;

    bool loadRuntimeConfig(RuntimeNetworkConfig* out_cfg) const;
    bool saveNetworkConfig(const RuntimeNetworkConfig& cfg);
};

}  // namespace tb_auth
