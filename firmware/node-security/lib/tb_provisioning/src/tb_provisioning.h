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
    uint32_t subscribe_settle_ms = 150UL;
    uint32_t response_timeout_ms = 10000UL;
    uint32_t backoff_initial_ms = 2000UL;
    uint32_t backoff_max_ms = 60000UL;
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
