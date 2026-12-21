#include "ble_provisioning_protocol.h"

#include <cstdio>
#include <cstring>

namespace ble_prov {
namespace {

bool appendChar(char* dst, size_t dst_size, size_t* pos, char c) {
    if (dst == nullptr || pos == nullptr || (*pos + 1U) >= dst_size) {
        return false;
    }
    dst[*pos] = c;
    ++(*pos);
    dst[*pos] = '\0';
    return true;
}

bool appendRaw(char* dst, size_t dst_size, size_t* pos, const char* text) {
    if (text == nullptr) {
        return false;
    }
    for (size_t i = 0U; text[i] != '\0'; ++i) {
        if (!appendChar(dst, dst_size, pos, text[i])) {
            return false;
        }
    }
    return true;
}

bool appendJsonEscapedString(char* dst, size_t dst_size, size_t* pos, const char* value) {
    if (value == nullptr || !appendChar(dst, dst_size, pos, '"')) {
        return false;
    }
    for (size_t i = 0U; value[i] != '\0'; ++i) {
        const unsigned char c = static_cast<unsigned char>(value[i]);
        switch (c) {
            case '"':
                if (!appendRaw(dst, dst_size, pos, "\\\"")) return false;
                break;
            case '\\':
                if (!appendRaw(dst, dst_size, pos, "\\\\")) return false;
                break;
            case '\n':
                if (!appendRaw(dst, dst_size, pos, "\\n")) return false;
                break;
            case '\r':
                if (!appendRaw(dst, dst_size, pos, "\\r")) return false;
                break;
            case '\t':
                if (!appendRaw(dst, dst_size, pos, "\\t")) return false;
                break;
            default:
                if (c < 0x20U) {
                    return false;
                }
                if (!appendChar(dst, dst_size, pos, static_cast<char>(c))) return false;
                break;
        }
    }
    return appendChar(dst, dst_size, pos, '"');
}

bool isWhitespace(uint8_t c) {
    return c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == '\0';
}

}  // namespace

size_t chunkCount(size_t total_len, size_t chunk_size) {
    if (total_len == 0U || chunk_size == 0U) {
        return 0U;
    }
    return (total_len + chunk_size - 1U) / chunk_size;
}

bool extractChunk(const char* src,
                  size_t src_len,
                  size_t chunk_idx,
                  size_t chunk_size,
                  char* out,
                  size_t out_size,
                  size_t* out_len) {
    if (out_len != nullptr) {
        *out_len = 0U;
    }
    if (out == nullptr || out_size == 0U) {
        return false;
    }
    out[0] = '\0';

    if (src == nullptr || src_len == 0U || chunk_size == 0U) {
        return false;
    }
    const size_t total_chunks = chunkCount(src_len, chunk_size);
    if (chunk_idx >= total_chunks) {
        return false;
    }

    const size_t offset = chunk_idx * chunk_size;
    const size_t remaining = src_len - offset;
    const size_t copy_len = (remaining < chunk_size) ? remaining : chunk_size;
    if (copy_len + 1U > out_size) {
        return false;
    }

    std::memcpy(out, src + offset, copy_len);
    out[copy_len] = '\0';
    if (out_len != nullptr) {
        *out_len = copy_len;
    }
    return true;
}

bool parseChunkIndex(const uint8_t* data, size_t len, size_t* out_idx) {
    if (data == nullptr || len == 0U || out_idx == nullptr) {
        return false;
    }
    if (len == 1U && data[0] < 32U) {
        *out_idx = static_cast<size_t>(data[0]);
        return true;
    }

    size_t start = 0U;
    size_t end = len;
    while (start < end && isWhitespace(data[start])) {
        ++start;
    }
    while (end > start && isWhitespace(data[end - 1U])) {
        --end;
    }
    if (start >= end) {
        return false;
    }

    size_t acc = 0U;
    for (size_t i = start; i < end; ++i) {
        if (data[i] < '0' || data[i] > '9') {
            return false;
        }
        acc = (acc * 10U) + static_cast<size_t>(data[i] - '0');
        if (acc > 1024U) {
            return false;
        }
    }
    *out_idx = acc;
    return true;
}

bool buildDeviceInfoJson(const char* serial_number,
                         const char* model_code,
                         size_t dev_b64_len,
                         size_t inter_b64_len,
                         size_t chunk_size,
                         char* out,
                         size_t out_size,
                         size_t* out_len) {
    if (out_len != nullptr) {
        *out_len = 0U;
    }
    if (out == nullptr || out_size < 2U || serial_number == nullptr || serial_number[0] == '\0' ||
        model_code == nullptr || model_code[0] == '\0' || chunk_size == 0U) {
        if (out != nullptr && out_size > 0U) {
            out[0] = '\0';
        }
        return false;
    }

    char num_buf[160]{};
    const size_t dev_chunks = chunkCount(dev_b64_len, chunk_size);
    const size_t inter_chunks = chunkCount(inter_b64_len, chunk_size);
    std::snprintf(num_buf,
                  sizeof(num_buf),
                  ",\"dev_len\":%lu,\"inter_len\":%lu,\"chunk\":%lu,"
                  "\"dev_chunks\":%lu,\"inter_chunks\":%lu}",
                  static_cast<unsigned long>(dev_b64_len),
                  static_cast<unsigned long>(inter_b64_len),
                  static_cast<unsigned long>(chunk_size),
                  static_cast<unsigned long>(dev_chunks),
                  static_cast<unsigned long>(inter_chunks));

    size_t pos = 0U;
    out[0] = '\0';
    const bool ok = appendRaw(out, out_size, &pos, "{\"v\":1,\"sn\":") &&
                    appendJsonEscapedString(out, out_size, &pos, serial_number) &&
                    appendRaw(out, out_size, &pos, ",\"mc\":") &&
                    appendJsonEscapedString(out, out_size, &pos, model_code) &&
                    appendRaw(out, out_size, &pos, num_buf);
    if (!ok) {
        out[0] = '\0';
        return false;
    }
    if (out_len != nullptr) {
        *out_len = pos;
    }
    return true;
}

BleProvisioningController::BleProvisioningController() {
    resetSession();
}

void BleProvisioningController::setStatus(ProvisionState new_state, const char* err_detail) {
    state_ = new_state;
    switch (new_state) {
        case ProvisionState::WAITING_CONFIG:
            std::snprintf(status_buf_, sizeof(status_buf_), "%s", "WAITING_CONFIG");
            break;
        case ProvisionState::SIGNING:
            std::snprintf(status_buf_, sizeof(status_buf_), "%s", "SIGNING");
            break;
        case ProvisionState::SIGNED:
            std::snprintf(status_buf_, sizeof(status_buf_), "%s", "SIGNED");
            break;
        case ProvisionState::SAVED_REBOOTING:
            std::snprintf(status_buf_, sizeof(status_buf_), "%s", "SAVED_REBOOTING");
            break;
        case ProvisionState::ERROR:
            if (err_detail != nullptr && err_detail[0] != '\0') {
                std::snprintf(status_buf_, sizeof(status_buf_), "ERROR:%s", err_detail);
            } else {
                std::snprintf(status_buf_, sizeof(status_buf_), "%s", "ERROR");
            }
            break;
    }
    status_dirty_ = true;
}

void BleProvisioningController::resetSession() {
    std::memset(pending_nonce_, 0, sizeof(pending_nonce_));
    sign_pending_ = false;
    std::memset(signature_b64_, 0, sizeof(signature_b64_));
    signature_dirty_ = false;
    resetConfigBuffer();
    reboot_scheduled_ = false;
    reboot_scheduled_ms_ = 0UL;
    setStatus(ProvisionState::WAITING_CONFIG);
    status_dirty_ = false;
}

void BleProvisioningController::resetConfigBuffer() {
    std::memset(config_buf_, 0, sizeof(config_buf_));
    config_len_ = 0U;
    config_brace_depth_ = 0;
    config_in_string_ = false;
    config_escape_ = false;
}

bool BleProvisioningController::onChallengeNonceWrite(const uint8_t* data, size_t len) {
    if (reboot_scheduled_) {
        return false;
    }
    if (data == nullptr || len == 0U) {
        setStatus(ProvisionState::ERROR, "empty_nonce");
        return false;
    }

    size_t trimmed_len = len;
    while (trimmed_len > 0U && isWhitespace(data[trimmed_len - 1U])) {
        --trimmed_len;
    }
    if (trimmed_len == 0U || trimmed_len > kMaxNonceLen) {
        setStatus(ProvisionState::ERROR, "invalid_nonce_len");
        return false;
    }

    for (size_t i = 0U; i < trimmed_len; ++i) {
        if (data[i] < 0x20U || data[i] > 0x7EU) {
            setStatus(ProvisionState::ERROR, "invalid_nonce_chars");
            return false;
        }
    }

    std::memcpy(pending_nonce_, data, trimmed_len);
    pending_nonce_[trimmed_len] = '\0';
    sign_pending_ = true;
    std::memset(signature_b64_, 0, sizeof(signature_b64_));
    signature_dirty_ = true;
    setStatus(ProvisionState::SIGNING);
    return true;
}

bool BleProvisioningController::consumePendingNonce(char* out_nonce, size_t out_size) {
    if (!sign_pending_ || out_nonce == nullptr || out_size == 0U) {
        return false;
    }
    const size_t len = std::strlen(pending_nonce_);
    if (len + 1U > out_size) {
        return false;
    }
    std::memcpy(out_nonce, pending_nonce_, len + 1U);
    sign_pending_ = false;
    return true;
}

void BleProvisioningController::onSigningComplete(bool ok,
                                                  const char* sig_b64,
                                                  const char* err_detail) {
    if (!ok || sig_b64 == nullptr || sig_b64[0] == '\0' ||
        std::strlen(sig_b64) >= sizeof(signature_b64_)) {
        std::memset(signature_b64_, 0, sizeof(signature_b64_));
        signature_dirty_ = true;
        setStatus(ProvisionState::ERROR,
                  (err_detail != nullptr && err_detail[0] != '\0') ? err_detail : "sign_failed");
        return;
    }

    std::snprintf(signature_b64_, sizeof(signature_b64_), "%s", sig_b64);
    signature_dirty_ = true;
    setStatus(ProvisionState::SIGNED);
}

ConfigWriteOutcome BleProvisioningController::onConfigWrite(const uint8_t* data, size_t len) {
    if (reboot_scheduled_) {
        return ConfigWriteOutcome::INVALID;
    }
    if (data == nullptr || len == 0U) {
        resetConfigBuffer();
        setStatus(ProvisionState::ERROR, "empty_config");
        return ConfigWriteOutcome::INVALID;
    }

    size_t effective_len = len;
    while (effective_len > 0U && data[effective_len - 1U] == '\0') {
        --effective_len;
    }
    if (effective_len == 0U) {
        resetConfigBuffer();
        setStatus(ProvisionState::ERROR, "empty_config");
        return ConfigWriteOutcome::INVALID;
    }

    // If a fresh JSON object starts before previous incomplete data finished, restart cleanly.
    size_t first_non_ws = 0U;
    while (first_non_ws < effective_len && isWhitespace(data[first_non_ws])) {
        ++first_non_ws;
    }
    if (config_len_ == 0U) {
        if (first_non_ws >= effective_len || data[first_non_ws] != '{') {
            setStatus(ProvisionState::ERROR, "config_expected_json");
            return ConfigWriteOutcome::INVALID;
        }
    } else if (config_brace_depth_ > 0 && first_non_ws < effective_len &&
               data[first_non_ws] == '{' && !config_in_string_) {
        // Heuristic: only reset if caller appears to send a full new JSON object.
        if (effective_len > 1U && data[effective_len - 1U] == '}') {
            resetConfigBuffer();
        }
    }

    if (config_len_ + effective_len > kMaxConfigJsonLen) {
        resetConfigBuffer();
        setStatus(ProvisionState::ERROR, "config_too_large");
        return ConfigWriteOutcome::INVALID;
    }

    for (size_t i = 0U; i < effective_len; ++i) {
        const char ch = static_cast<char>(data[i]);
        config_buf_[config_len_++] = ch;

        if (config_in_string_) {
            if (config_escape_) {
                config_escape_ = false;
            } else if (ch == '\\') {
                config_escape_ = true;
            } else if (ch == '"') {
                config_in_string_ = false;
            }
            continue;
        }

        if (ch == '"') {
            config_in_string_ = true;
        } else if (ch == '{') {
            ++config_brace_depth_;
        } else if (ch == '}') {
            --config_brace_depth_;
            if (config_brace_depth_ < 0) {
                resetConfigBuffer();
                setStatus(ProvisionState::ERROR, "config_malformed_json");
                return ConfigWriteOutcome::INVALID;
            }
        }
    }
    config_buf_[config_len_] = '\0';

    if (config_brace_depth_ == 0 && config_len_ >= 2U) {
        return ConfigWriteOutcome::READY;
    }
    return ConfigWriteOutcome::NEED_MORE;
}

void BleProvisioningController::onConfigApplyResult(bool ok,
                                                    uint32_t now_ms,
                                                    const char* err_detail) {
    if (ok) {
        resetConfigBuffer();
        reboot_scheduled_ = true;
        reboot_scheduled_ms_ = now_ms;
        setStatus(ProvisionState::SAVED_REBOOTING);
    } else {
        resetConfigBuffer();
        setStatus(ProvisionState::ERROR,
                  (err_detail != nullptr && err_detail[0] != '\0') ? err_detail : "invalid_config");
    }
}

bool BleProvisioningController::shouldRebootNow(uint32_t now_ms) const {
    if (!reboot_scheduled_) {
        return false;
    }
    return static_cast<uint32_t>(now_ms - reboot_scheduled_ms_) >= kRebootDelayMs;
}

bool BleProvisioningController::consumeStatusDirty() {
    if (!status_dirty_) {
        return false;
    }
    status_dirty_ = false;
    return true;
}

bool BleProvisioningController::consumeSignatureDirty() {
    if (!signature_dirty_) {
        return false;
    }
    signature_dirty_ = false;
    return true;
}

}  // namespace ble_prov
