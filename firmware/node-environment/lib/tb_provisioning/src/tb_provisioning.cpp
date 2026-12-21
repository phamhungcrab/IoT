#include "tb_provisioning.h"

#include <cstdio>
#include <cstring>

namespace tb_auth {
namespace {

bool startsWith(const char* str, const char* prefix) {
    if (str == nullptr || prefix == nullptr) {
        return false;
    }
    const size_t prefix_len = std::strlen(prefix);
    return std::strncmp(str, prefix, prefix_len) == 0;
}

bool isWhitespace(char c) {
    return c == ' ' || c == '\t' || c == '\r' || c == '\n';
}

bool parseJsonStringToken(const char* json,
                          size_t json_len,
                          size_t* io_pos,
                          char* out_buf,
                          size_t out_size) {
    if (json == nullptr || io_pos == nullptr || *io_pos >= json_len || json[*io_pos] != '"') {
        return false;
    }
    size_t i = *io_pos + 1U;
    size_t out_idx = 0U;

    while (i < json_len) {
        const char c = json[i++];
        if (c == '"') {
            if (out_buf != nullptr && out_size > 0U) {
                out_buf[out_idx] = '\0';
            }
            *io_pos = i;
            return true;
        }
        if (static_cast<unsigned char>(c) < 0x20U) {
            return false;  // Unescaped control character in JSON string
        }
        char decoded = c;
        if (c == '\\') {
            if (i >= json_len) {
                return false;
            }
            const char esc = json[i++];
            switch (esc) {
                case '"':
                    decoded = '"';
                    break;
                case '\\':
                    decoded = '\\';
                    break;
                case '/':
                    decoded = '/';
                    break;
                case 'b':
                    decoded = '\b';
                    break;
                case 'f':
                    decoded = '\f';
                    break;
                case 'n':
                    decoded = '\n';
                    break;
                case 'r':
                    decoded = '\r';
                    break;
                case 't':
                    decoded = '\t';
                    break;
                case 'u': {
                    // Validate 4 hex digits; replace non-ASCII/escape safely with '?'
                    if (i + 4U > json_len) {
                        return false;
                    }
                    for (size_t k = 0U; k < 4U; ++k) {
                        const char h = json[i + k];
                        const bool is_hex = (h >= '0' && h <= '9') || (h >= 'a' && h <= 'f') ||
                                            (h >= 'A' && h <= 'F');
                        if (!is_hex) {
                            return false;
                        }
                    }
                    i += 4U;
                    decoded = '?';
                    break;
                }
                default:
                    return false;
            }
        }

        if (out_buf != nullptr && out_size > 0U) {
            if (out_idx + 1U >= out_size) {
                return false;  // Output buffer too small for value
            }
            out_buf[out_idx++] = decoded;
        }
    }

    return false;  // Unterminated string
}

bool skipJsonValue(const char* json, size_t json_len, size_t* io_pos) {
    if (json == nullptr || io_pos == nullptr || *io_pos >= json_len) {
        return false;
    }
    const char c = json[*io_pos];
    if (c == '"') {
        return parseJsonStringToken(json, json_len, io_pos, nullptr, 0U);
    }
    if (c == '{' || c == '[') {
        int depth = 0;
        bool in_string = false;
        while (*io_pos < json_len) {
            const char ch = json[(*io_pos)++];
            if (in_string) {
                if (ch == '\\') {
                    if (*io_pos >= json_len) {
                        return false;
                    }
                    ++(*io_pos);
                } else if (ch == '"') {
                    in_string = false;
                }
                continue;
            }
            if (ch == '"') {
                in_string = true;
            } else if (ch == '{' || ch == '[') {
                ++depth;
            } else if (ch == '}' || ch == ']') {
                --depth;
                if (depth == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    // Primitive (number, true, false, null)
    while (*io_pos < json_len) {
        const char ch = json[*io_pos];
        if (ch == ',' || ch == '}' || ch == ']' || isWhitespace(ch)) {
            return true;
        }
        ++(*io_pos);
    }
    return false;
}

}  // namespace

bool ProvisioningManager::isConfiguredValue(const char* value) {
    if (value == nullptr || value[0] == '\0') {
        return false;
    }
    if (startsWith(value, "YOUR_") || startsWith(value, "PUT_") ||
        startsWith(value, "REPLACE_") || startsWith(value, "PLACEHOLDER_")) {
        return false;
    }
    if (std::strcmp(value, "NODE_A_ACCESS_TOKEN") == 0 ||
        std::strcmp(value, "NODE_B_ACCESS_TOKEN") == 0) {
        return false;
    }
    return true;
}

const char* ProvisioningManager::phaseToString(AuthPhase phase) {
    switch (phase) {
        case AuthPhase::UNCONFIGURED:
            return "UNCONFIGURED";
        case AuthPhase::NEED_PROVISION:
            return "NEED_PROVISION";
        case AuthPhase::PROVISION_WAIT_SUB_DELAY:
            return "PROVISION_WAIT_SUB_DELAY";
        case AuthPhase::PROVISION_WAIT_RESPONSE:
            return "PROVISION_WAIT_RESPONSE";
        case AuthPhase::PROVISION_BACKOFF:
            return "PROVISION_BACKOFF";
        case AuthPhase::READY_OPERATIONAL:
            return "READY_OPERATIONAL";
        default:
            return "UNKNOWN";
    }
}

const char* ProvisioningManager::sourceToString(CredentialSource source) {
    switch (source) {
        case CredentialSource::NONE:
            return "NONE";
        case CredentialSource::NVS_PROVISIONED:
            return "NVS_PROVISIONED";
        case CredentialSource::PROVISIONED_RUNTIME:
            return "PROVISIONED_RUNTIME";
        case CredentialSource::STATIC_FALLBACK:
            return "STATIC_FALLBACK";
        default:
            return "UNKNOWN";
    }
}

void ProvisioningManager::copyBounded(char* dst, size_t dst_size, const char* src) {
    if (dst == nullptr || dst_size == 0U) {
        return;
    }
    if (src == nullptr) {
        dst[0] = '\0';
        return;
    }
    std::strncpy(dst, src, dst_size - 1U);
    dst[dst_size - 1U] = '\0';
}

void ProvisioningManager::setLastError(const char* msg) {
    copyBounded(status_.last_error, sizeof(status_.last_error), msg);
}

void ProvisioningManager::begin(const ProvisioningConfig& config, ICredentialStore& store) {
    config_ = config;
    if (config_.response_timeout_ms < kMinTimeoutMs) {
        config_.response_timeout_ms = 10000UL;
    }
    if (config_.backoff_initial_ms < kMinBackoffMs) {
        config_.backoff_initial_ms = 2000UL;
    }
    if (config_.backoff_max_ms < config_.backoff_initial_ms) {
        config_.backoff_max_ms = config_.backoff_initial_ms;
    }

    status_ = ProvisioningStatus{};
    device_name_[0] = '\0';
    provision_key_[0] = '\0';
    provision_secret_[0] = '\0';
    access_token_[0] = '\0';
    state_entered_ms_ = 0UL;

    const bool has_device_name = isConfiguredValue(config_.device_name) &&
                                 std::strlen(config_.device_name) <= kMaxDeviceNameLen;
    const bool has_prov_key = isConfiguredValue(config_.provision_key) &&
                              std::strlen(config_.provision_key) <= kMaxCredentialKeyLen;
    const bool has_prov_secret = isConfiguredValue(config_.provision_secret) &&
                                 std::strlen(config_.provision_secret) <= kMaxCredentialKeyLen;

    if (has_device_name) {
        copyBounded(device_name_, sizeof(device_name_), config_.device_name);
    }
    if (has_prov_key) {
        copyBounded(provision_key_, sizeof(provision_key_), config_.provision_key);
    }
    if (has_prov_secret) {
        copyBounded(provision_secret_, sizeof(provision_secret_), config_.provision_secret);
    }
    provision_config_valid_ = has_device_name && has_prov_key && has_prov_secret;

    char stored_device[kMaxDeviceNameLen + 1]{};
    char stored_token[kMaxAccessTokenLen + 1]{};
    if (store.load(stored_device, sizeof(stored_device), stored_token, sizeof(stored_token)) &&
        isConfiguredValue(stored_token)) {
        // In legacy MQTT provisioning mode, invalidate NVS if firmware config specifies a different device_name.
        // In X.509/runtime mode (enable_mqtt_provisioning == false), runtime config owns device_name and NVS Wi-Fi/MQTT settings.
        if (config_.enable_mqtt_provisioning && has_device_name && stored_device[0] != '\0' &&
            std::strcmp(stored_device, device_name_) != 0) {
            store.clear();
            status_.device_name_mismatch_cleared = true;
            setLastError("nvs_device_name_mismatch_cleared");
        } else {
            copyBounded(access_token_, sizeof(access_token_), stored_token);
            if (stored_device[0] != '\0') {
                copyBounded(device_name_, sizeof(device_name_), stored_device);
            }
            status_.phase = AuthPhase::READY_OPERATIONAL;
            status_.credential_source = CredentialSource::NVS_PROVISIONED;
            return;
        }
    }

    if (config_.enable_mqtt_provisioning && provision_config_valid_) {
        status_.phase = AuthPhase::NEED_PROVISION;
        status_.credential_source = CredentialSource::NONE;
        return;
    }

    if (isConfiguredValue(config_.fallback_access_token) &&
        std::strlen(config_.fallback_access_token) <= kMaxAccessTokenLen) {
        copyBounded(access_token_, sizeof(access_token_), config_.fallback_access_token);
        status_.phase = AuthPhase::READY_OPERATIONAL;
        status_.credential_source = CredentialSource::STATIC_FALLBACK;
        return;
    }

    status_.phase = AuthPhase::UNCONFIGURED;
    status_.credential_source = CredentialSource::NONE;
    setLastError(config_.enable_mqtt_provisioning ? "missing_provisioning_and_token_config"
                                                  : "awaiting_x509_pairing_config");
}

void ProvisioningManager::resetCredentials(ICredentialStore& store) {
    store.clear();
    access_token_[0] = '\0';
    status_.nvs_save_failed = false;
    status_.current_backoff_ms = 0UL;
    status_.provision_attempts = 0UL;
    status_.provision_failures = 0UL;
    state_entered_ms_ = 0UL;

    if (config_.enable_mqtt_provisioning && provision_config_valid_) {
        status_.phase = AuthPhase::NEED_PROVISION;
        status_.credential_source = CredentialSource::NONE;
        setLastError("credentials_reset_by_request");
    } else if (isConfiguredValue(config_.fallback_access_token) &&
               std::strlen(config_.fallback_access_token) <= kMaxAccessTokenLen) {
        copyBounded(access_token_, sizeof(access_token_), config_.fallback_access_token);
        status_.phase = AuthPhase::READY_OPERATIONAL;
        status_.credential_source = CredentialSource::STATIC_FALLBACK;
        setLastError("credentials_reset_using_fallback");
    } else {
        status_.phase = AuthPhase::UNCONFIGURED;
        status_.credential_source = CredentialSource::NONE;
        setLastError("credentials_reset_unconfigured");
    }
}

bool ProvisioningManager::applyExternalToken(const char* device_name,
                                             const char* access_token,
                                             ICredentialStore& store) {
    if (!isConfiguredValue(access_token) || std::strlen(access_token) > kMaxAccessTokenLen) {
        return false;
    }

    if (isConfiguredValue(device_name) && std::strlen(device_name) <= kMaxDeviceNameLen) {
        copyBounded(device_name_, sizeof(device_name_), device_name);
    }
    copyBounded(access_token_, sizeof(access_token_), access_token);

    if (!store.save(device_name_, access_token_)) {
        status_.nvs_save_failed = true;
        setLastError("nvs_save_failed_using_ram_token");
    } else {
        status_.nvs_save_failed = false;
        setLastError("");
    }

    status_.current_backoff_ms = 0UL;
    status_.phase = AuthPhase::READY_OPERATIONAL;
    status_.credential_source = CredentialSource::PROVISIONED_RUNTIME;
    return true;
}

void ProvisioningManager::onNetworkDisconnected(uint32_t now_ms) {
    // Preserve operational token on temporary Wi-Fi/MQTT outages.
    if (status_.phase == AuthPhase::PROVISION_WAIT_SUB_DELAY ||
        status_.phase == AuthPhase::PROVISION_WAIT_RESPONSE) {
        enterBackoff(now_ms, "network_disconnected_during_provision");
    }
}

bool ProvisioningManager::canAttemptProvision(uint32_t now_ms) const {
    if (status_.phase == AuthPhase::NEED_PROVISION) {
        return true;
    }
    if (status_.phase == AuthPhase::PROVISION_BACKOFF) {
        return static_cast<uint32_t>(now_ms - state_entered_ms_) >= status_.current_backoff_ms;
    }
    return false;
}

void ProvisioningManager::onProvisionConnected(uint32_t now_ms) {
    if (status_.phase != AuthPhase::NEED_PROVISION &&
        status_.phase != AuthPhase::PROVISION_BACKOFF) {
        return;
    }
    ++status_.provision_attempts;
    state_entered_ms_ = now_ms;
    status_.phase = AuthPhase::PROVISION_WAIT_SUB_DELAY;
}

bool ProvisioningManager::shouldSendProvisionRequest(uint32_t now_ms) const {
    if (status_.phase != AuthPhase::PROVISION_WAIT_SUB_DELAY) {
        return false;
    }
    return static_cast<uint32_t>(now_ms - state_entered_ms_) >= config_.subscribe_settle_ms;
}

void ProvisioningManager::onProvisionRequestSent(uint32_t now_ms) {
    if (status_.phase != AuthPhase::PROVISION_WAIT_SUB_DELAY) {
        return;
    }
    state_entered_ms_ = now_ms;
    status_.phase = AuthPhase::PROVISION_WAIT_RESPONSE;
}

bool ProvisioningManager::isProvisionTimedOut(uint32_t now_ms) const {
    if (status_.phase != AuthPhase::PROVISION_WAIT_RESPONSE) {
        return false;
    }
    return static_cast<uint32_t>(now_ms - state_entered_ms_) >= config_.response_timeout_ms;
}

void ProvisioningManager::onProvisionFailure(uint32_t now_ms, const char* reason) {
    if (status_.phase == AuthPhase::READY_OPERATIONAL ||
        status_.phase == AuthPhase::UNCONFIGURED) {
        return;
    }
    enterBackoff(now_ms, (reason != nullptr && reason[0] != '\0') ? reason : "provision_failed");
}

void ProvisioningManager::enterBackoff(uint32_t now_ms, const char* reason) {
    ++status_.provision_failures;
    setLastError(reason);

    if (status_.current_backoff_ms == 0UL) {
        status_.current_backoff_ms = config_.backoff_initial_ms;
    } else {
        const uint32_t doubled = (status_.current_backoff_ms <= (config_.backoff_max_ms / 2UL))
                                     ? (status_.current_backoff_ms * 2UL)
                                     : config_.backoff_max_ms;
        status_.current_backoff_ms = doubled;
    }
    state_entered_ms_ = now_ms;
    status_.phase = AuthPhase::PROVISION_BACKOFF;
}

bool ProvisioningManager::appendJsonEscaped(char* dst,
                                            size_t dst_size,
                                            size_t* pos,
                                            const char* src) {
    if (dst == nullptr || pos == nullptr || src == nullptr) {
        return false;
    }
    for (size_t i = 0U; src[i] != '\0'; ++i) {
        const char c = src[i];
        if (static_cast<unsigned char>(c) < 0x20U) {
            return false;
        }
        if (c == '"' || c == '\\') {
            if (*pos + 2U >= dst_size) {
                return false;
            }
            dst[(*pos)++] = '\\';
            dst[(*pos)++] = c;
        } else {
            if (*pos + 1U >= dst_size) {
                return false;
            }
            dst[(*pos)++] = c;
        }
    }
    dst[*pos] = '\0';
    return true;
}

bool ProvisioningManager::buildProvisionRequestJson(char* out_buf, size_t out_size) const {
    if (!provision_config_valid_ || out_buf == nullptr || out_size < 64U) {
        return false;
    }

    size_t pos = 0U;
    auto appendLiteral = [&](const char* lit) -> bool {
        const size_t len = std::strlen(lit);
        if (pos + len >= out_size) {
            return false;
        }
        std::memcpy(out_buf + pos, lit, len);
        pos += len;
        out_buf[pos] = '\0';
        return true;
    };

    if (!appendLiteral("{\"deviceName\":\"") ||
        !appendJsonEscaped(out_buf, out_size, &pos, device_name_) ||
        !appendLiteral("\",\"provisionDeviceKey\":\"") ||
        !appendJsonEscaped(out_buf, out_size, &pos, provision_key_) ||
        !appendLiteral("\",\"provisionDeviceSecret\":\"") ||
        !appendJsonEscaped(out_buf, out_size, &pos, provision_secret_) ||
        !appendLiteral("\"}")) {
        out_buf[0] = '\0';
        return false;
    }
    return true;
}

namespace {

bool extractJsonFieldValue(const char* json,
                           size_t json_len,
                           const char* target_key,
                           bool* out_was_string,
                           char* out_val,
                           size_t out_size) {
    if (json == nullptr || json_len == 0U || target_key == nullptr || out_val == nullptr ||
        out_size == 0U) {
        return false;
    }
    out_val[0] = '\0';
    if (out_was_string != nullptr) {
        *out_was_string = false;
    }

    size_t pos = 0U;
    while (pos < json_len && isWhitespace(json[pos])) {
        ++pos;
    }
    if (pos >= json_len || json[pos] != '{') {
        return false;
    }
    ++pos;

    while (pos < json_len) {
        while (pos < json_len && isWhitespace(json[pos])) {
            ++pos;
        }
        if (pos >= json_len || json[pos] == '}' || json[pos] != '"') {
            return false;
        }

        char key_buf[64]{};
        if (!parseJsonStringToken(json, json_len, &pos, key_buf, sizeof(key_buf))) {
            return false;
        }

        while (pos < json_len && isWhitespace(json[pos])) {
            ++pos;
        }
        if (pos >= json_len || json[pos] != ':') {
            return false;
        }
        ++pos;

        while (pos < json_len && isWhitespace(json[pos])) {
            ++pos;
        }
        if (pos >= json_len) {
            return false;
        }

        if (std::strcmp(key_buf, target_key) == 0) {
            if (json[pos] == '"') {
                if (out_was_string != nullptr) {
                    *out_was_string = true;
                }
                return parseJsonStringToken(json, json_len, &pos, out_val, out_size);
            }
            const size_t start = pos;
            if (!skipJsonValue(json, json_len, &pos)) {
                return false;
            }
            const size_t val_len = pos - start;
            if (val_len == 0U || val_len >= out_size) {
                return false;
            }
            std::memcpy(out_val, json + start, val_len);
            out_val[val_len] = '\0';
            return true;
        }

        if (!skipJsonValue(json, json_len, &pos)) {
            return false;
        }

        while (pos < json_len && isWhitespace(json[pos])) {
            ++pos;
        }
        if (pos < json_len && json[pos] == ',') {
            ++pos;
        } else {
            return false;
        }
    }
    return false;
}

bool parseUint16Digits(const char* text, uint16_t* out_val) {
    if (text == nullptr || text[0] == '\0' || out_val == nullptr) {
        return false;
    }
    uint32_t acc = 0UL;
    for (size_t i = 0U; text[i] != '\0'; ++i) {
        if (text[i] < '0' || text[i] > '9') {
            return false;
        }
        acc = (acc * 10UL) + static_cast<uint32_t>(text[i] - '0');
        if (acc > 65535UL) {
            return false;
        }
    }
    if (acc == 0UL) {
        return false;
    }
    *out_val = static_cast<uint16_t>(acc);
    return true;
}

}  // namespace

bool ProvisioningManager::extractJsonStringField(const char* json,
                                                 size_t json_len,
                                                 const char* target_key,
                                                 char* out_val,
                                                 size_t out_size) {
    bool was_string = false;
    if (!extractJsonFieldValue(json, json_len, target_key, &was_string, out_val, out_size) ||
        !was_string) {
        if (out_val != nullptr && out_size > 0U) {
            out_val[0] = '\0';
        }
        return false;
    }
    return true;
}

bool ProvisioningManager::handleProvisionResponse(const uint8_t* payload,
                                                  size_t length,
                                                  uint32_t now_ms,
                                                  ICredentialStore& store) {
    if (status_.phase != AuthPhase::PROVISION_WAIT_RESPONSE &&
        status_.phase != AuthPhase::PROVISION_WAIT_SUB_DELAY) {
        return false;
    }

    if (payload == nullptr || length == 0U || length > 1024U) {
        enterBackoff(now_ms, "empty_or_oversize_provision_response");
        return false;
    }

    const char* json = reinterpret_cast<const char*>(payload);
    char status_str[24]{};
    if (!extractJsonStringField(json, length, "status", status_str, sizeof(status_str))) {
        enterBackoff(now_ms, "malformed_provision_response");
        return false;
    }

    if (std::strcmp(status_str, "SUCCESS") != 0) {
        char err_msg[kMaxErrorMsgLen + 1]{};
        if (extractJsonStringField(json, length, "errorMsg", err_msg, sizeof(err_msg)) &&
            err_msg[0] != '\0') {
            enterBackoff(now_ms, err_msg);
        } else {
            enterBackoff(now_ms, "provision_rejected_failure");
        }
        return false;
    }

    char cred_type[32]{};
    if (!extractJsonStringField(json, length, "credentialsType", cred_type, sizeof(cred_type))) {
        enterBackoff(now_ms, "missing_credentials_type");
        return false;
    }
    if (std::strcmp(cred_type, "ACCESS_TOKEN") != 0) {
        enterBackoff(now_ms, "unsupported_credentials_type");
        return false;
    }

    char token_buf[kMaxAccessTokenLen + 1]{};
    if (!extractJsonStringField(json, length, "credentialsValue", token_buf, sizeof(token_buf)) ||
        !isConfiguredValue(token_buf)) {
        enterBackoff(now_ms, "invalid_credentials_value");
        return false;
    }

    copyBounded(access_token_, sizeof(access_token_), token_buf);
    if (!store.save(device_name_, access_token_)) {
        status_.nvs_save_failed = true;
        setLastError("nvs_save_failed_using_ram_token");
    } else {
        status_.nvs_save_failed = false;
        setLastError("");
    }

    status_.current_backoff_ms = 0UL;
    status_.phase = AuthPhase::READY_OPERATIONAL;
    status_.credential_source = CredentialSource::PROVISIONED_RUNTIME;
    return true;
}

bool parseRuntimeConfigJson(const char* json, size_t json_len, RuntimeNetworkConfig* out_cfg) {
    if (json == nullptr || json_len == 0U || out_cfg == nullptr) {
        return false;
    }
    RuntimeNetworkConfig parsed{};

    bool was_string = false;
    if (!extractJsonFieldValue(json,
                               json_len,
                               "access_token",
                               &was_string,
                               parsed.access_token,
                               sizeof(parsed.access_token)) ||
        !was_string || !ProvisioningManager::isConfiguredValue(parsed.access_token)) {
        return false;
    }

    if (extractJsonFieldValue(json,
                              json_len,
                              "device_name",
                              &was_string,
                              parsed.device_name,
                              sizeof(parsed.device_name))) {
        if (!was_string) {
            return false;
        }
    }

    if (extractJsonFieldValue(json,
                              json_len,
                              "wifi_ssid",
                              &was_string,
                              parsed.wifi_ssid,
                              sizeof(parsed.wifi_ssid))) {
        if (!was_string || parsed.wifi_ssid[0] == '\0') {
            return false;
        }
    }

    if (extractJsonFieldValue(json,
                              json_len,
                              "wifi_password",
                              &was_string,
                              parsed.wifi_password,
                              sizeof(parsed.wifi_password))) {
        if (!was_string) {
            return false;
        }
    }

    if (extractJsonFieldValue(json,
                              json_len,
                              "mqtt_host",
                              &was_string,
                              parsed.mqtt_host,
                              sizeof(parsed.mqtt_host))) {
        if (!was_string || parsed.mqtt_host[0] == '\0') {
            return false;
        }
    }

    char port_buf[16]{};
    if (extractJsonFieldValue(json, json_len, "mqtt_port", &was_string, port_buf, sizeof(port_buf))) {
        if (!parseUint16Digits(port_buf, &parsed.mqtt_port)) {
            return false;
        }
    }

    *out_cfg = parsed;
    return true;
}

void FactoryResetDetector::reset() {
    last_raw_pressed_ = false;
    stable_pressed_ = false;
    triggered_in_hold_ = false;
    raw_changed_ms_ = 0UL;
    press_started_ms_ = 0UL;
}

bool FactoryResetDetector::update(uint32_t now_ms, bool raw_pressed) {
    if (raw_pressed != last_raw_pressed_) {
        last_raw_pressed_ = raw_pressed;
        raw_changed_ms_ = now_ms;
    }

    if (static_cast<uint32_t>(now_ms - raw_changed_ms_) >= debounce_ms_) {
        if (raw_pressed != stable_pressed_) {
            stable_pressed_ = raw_pressed;
            if (stable_pressed_) {
                press_started_ms_ = now_ms;
                triggered_in_hold_ = false;
            } else {
                triggered_in_hold_ = false;
            }
        }
    }

    if (stable_pressed_ && !triggered_in_hold_ &&
        static_cast<uint32_t>(now_ms - press_started_ms_) >= hold_ms_) {
        triggered_in_hold_ = true;
        return true;
    }
    return false;
}

}  // namespace tb_auth
