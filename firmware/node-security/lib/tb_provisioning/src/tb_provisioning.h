#pragma once

#include <cstddef>
#include <cstdint>

namespace tb_auth {

enum class AuthPhase : uint8_t {
    UNCONFIGURED = 0,
    NEED_PROVISION = 1,
    PROVISION_WAIT_SUB_DELAY = 2,
    PROVISION_WAIT_RESPONSE = 3,
    PROVISION_BACKOFF = 4,
    READY_OPERATIONAL = 5
};

enum class CredentialSource : uint8_t {
    NONE = 0,
    NVS_PROVISIONED = 1,
    PROVISIONED_RUNTIME = 2,
    STATIC_FALLBACK = 3
};

class ICredentialStore {
public:
    virtual ~ICredentialStore() = default;

    // Loads stored device_name and access_token from persistent storage.
    // Returns true if a non-empty access_token was loaded.
    virtual bool load(char* out_device_name,
                      size_t device_name_size,
                      char* out_access_token,
                      size_t access_token_size) = 0;

    // Saves device_name and access_token to persistent storage.
    virtual bool save(const char* device_name, const char* access_token) = 0;

    // Clears stored provisioning credentials.
    virtual bool clear() = 0;
};

struct ProvisioningConfig {
    const char* device_name = nullptr;
    const char* provision_key = nullptr;
    const char* provision_secret = nullptr;
    const char* fallback_access_token = nullptr;
    bool enable_mqtt_provisioning = true;
    uint32_t subscribe_settle_ms = 150UL;
    uint32_t response_timeout_ms = 10000UL;
    uint32_t backoff_initial_ms = 2000UL;
    uint32_t backoff_max_ms = 60000UL;
};

struct RuntimeNetworkConfig {
    static constexpr size_t kMaxWifiSsidLen = 32U;
    static constexpr size_t kMaxWifiPasswordLen = 64U;
    static constexpr size_t kMaxMqttHostLen = 128U;
    static constexpr size_t kMaxDeviceNameLen = 64U;
    static constexpr size_t kMaxAccessTokenLen = 96U;

    char device_name[kMaxDeviceNameLen + 1]{};
    char access_token[kMaxAccessTokenLen + 1]{};
    char wifi_ssid[kMaxWifiSsidLen + 1]{};
    char wifi_password[kMaxWifiPasswordLen + 1]{};
    char mqtt_host[kMaxMqttHostLen + 1]{};
    uint16_t mqtt_port = 0U;

    bool hasWifiSsid() const { return wifi_ssid[0] != '\0'; }
    bool hasMqttHost() const { return mqtt_host[0] != '\0'; }
    bool hasAccessToken() const { return access_token[0] != '\0'; }
};

// Parses JSON payload from Serial/BLE (e.g. {"wifi_ssid":"...","wifi_password":"...",
// "mqtt_host":"...","mqtt_port":1883,"access_token":"...","device_name":"node-a"}).
bool parseRuntimeConfigJson(const char* json, size_t json_len, RuntimeNetworkConfig* out_cfg);

// Non-blocking debounced hold detector for physical Factory Reset button (active-low BOOT pin).
class FactoryResetDetector {
public:
    static constexpr uint32_t kDefaultDebounceMs = 50UL;
    static constexpr uint32_t kDefaultHoldMs = 3000UL;

    FactoryResetDetector(uint32_t hold_ms = kDefaultHoldMs,
                           uint32_t debounce_ms = kDefaultDebounceMs)
        : hold_ms_(hold_ms >= 500UL ? hold_ms : 500UL),
          debounce_ms_(debounce_ms >= 10UL ? debounce_ms : 10UL) {}

    // Returns true once when the button has been stably held for hold_ms_.
    bool update(uint32_t now_ms, bool raw_pressed);
    void reset();
    bool isDebouncedPressed() const { return stable_pressed_; }

private:
    uint32_t hold_ms_ = kDefaultHoldMs;
    uint32_t debounce_ms_ = kDefaultDebounceMs;
    bool last_raw_pressed_ = false;
    bool stable_pressed_ = false;
    bool triggered_in_hold_ = false;
    uint32_t raw_changed_ms_ = 0UL;
    uint32_t press_started_ms_ = 0UL;
};

struct ProvisioningStatus {
    AuthPhase phase = AuthPhase::UNCONFIGURED;
    CredentialSource credential_source = CredentialSource::NONE;
    bool nvs_save_failed = false;
    bool device_name_mismatch_cleared = false;
    uint32_t provision_attempts = 0UL;
    uint32_t provision_failures = 0UL;
    uint32_t current_backoff_ms = 0UL;
    char last_error[96]{};
};

// Pure C++17 non-blocking state machine and JSON codec for ThingsBoard MQTT Device Provisioning.
class ProvisioningManager {
public:
    static constexpr size_t kMaxDeviceNameLen = 64U;
    static constexpr size_t kMaxCredentialKeyLen = 64U;
    static constexpr size_t kMaxAccessTokenLen = 96U;
    static constexpr size_t kMaxErrorMsgLen = 96U;
    static constexpr uint32_t kMinTimeoutMs = 100UL;
    static constexpr uint32_t kMinBackoffMs = 100UL;

    ProvisioningManager() = default;

    void begin(const ProvisioningConfig& config, ICredentialStore& store);
    void resetCredentials(ICredentialStore& store);
    bool applyExternalToken(const char* device_name,
                            const char* access_token,
                            ICredentialStore& store);

    void onNetworkDisconnected(uint32_t now_ms);
    bool canAttemptProvision(uint32_t now_ms) const;
    void onProvisionConnected(uint32_t now_ms);
    bool shouldSendProvisionRequest(uint32_t now_ms) const;
    void onProvisionRequestSent(uint32_t now_ms);
    bool isProvisionTimedOut(uint32_t now_ms) const;
    void onProvisionFailure(uint32_t now_ms, const char* reason);

    // Builds {"deviceName":"...","provisionDeviceKey":"...","provisionDeviceSecret":"..."}.
    bool buildProvisionRequestJson(char* out_buf, size_t out_size) const;

    // Parses /provision/response JSON payload and saves ACCESS_TOKEN on SUCCESS.
    // Returns true if provisioning succeeded and transitioned to READY_OPERATIONAL.
    bool handleProvisionResponse(const uint8_t* payload,
                                 size_t length,
                                 uint32_t now_ms,
                                 ICredentialStore& store);

    AuthPhase phase() const { return status_.phase; }
    CredentialSource credentialSource() const { return status_.credential_source; }
    const ProvisioningStatus& status() const { return status_; }
    const char* deviceName() const { return device_name_; }
    const char* accessToken() const { return access_token_; }
    bool hasAccessToken() const { return access_token_[0] != '\0'; }
    bool isProvisionConfigValid() const { return provision_config_valid_; }

    static bool isConfiguredValue(const char* value);
    static const char* phaseToString(AuthPhase phase);
    static const char* sourceToString(CredentialSource source);

private:
    ProvisioningConfig config_{};
    ProvisioningStatus status_{};

    char device_name_[kMaxDeviceNameLen + 1]{};
    char provision_key_[kMaxCredentialKeyLen + 1]{};
    char provision_secret_[kMaxCredentialKeyLen + 1]{};
    char access_token_[kMaxAccessTokenLen + 1]{};
    bool provision_config_valid_ = false;

    uint32_t state_entered_ms_ = 0UL;

    void copyBounded(char* dst, size_t dst_size, const char* src);
    void setLastError(const char* msg);
    void enterBackoff(uint32_t now_ms, const char* reason);
    static bool extractJsonStringField(const char* json,
                                       size_t json_len,
                                       const char* target_key,
                                       char* out_val,
                                       size_t out_size);
    static bool appendJsonEscaped(char* dst, size_t dst_size, size_t* pos, const char* src);
};

}  // namespace tb_auth
