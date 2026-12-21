#pragma once

#include <cstddef>
#include <cstdint>

namespace ble_prov {

constexpr const char* kServiceUuid = "e7b50001-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharDeviceInfoUuid = "e7b50002-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharChallengeNonceUuid = "e7b50003-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharDeviceCertUuid = "e7b50004-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharIntermediateCertUuid = "e7b50005-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharNonceSignatureUuid = "e7b50006-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharProvisionConfigUuid = "e7b50007-8c3a-4f1b-9a2d-504d48390000";
constexpr const char* kCharProvisionStatusUuid = "e7b50008-8c3a-4f1b-9a2d-504d48390000";

constexpr size_t kCertChunkSize = 400U;
constexpr size_t kMaxNonceLen = 128U;
constexpr size_t kMaxSignatureB64Len = 160U;
constexpr size_t kMaxConfigJsonLen = 512U;
constexpr size_t kMaxDeviceInfoJsonLen = 256U;
constexpr size_t kMaxStatusLen = 64U;
constexpr uint32_t kRebootDelayMs = 500UL;

enum class ProvisionState : uint8_t {
    WAITING_CONFIG = 0,
    SIGNING = 1,
    SIGNED = 2,
    SAVED_REBOOTING = 3,
    ERROR = 4
};

enum class ConfigWriteOutcome : uint8_t {
    NEED_MORE = 0,
    READY = 1,
    INVALID = 2
};

size_t chunkCount(size_t total_len, size_t chunk_size = kCertChunkSize);

bool extractChunk(const char* src,
                  size_t src_len,
                  size_t chunk_idx,
                  size_t chunk_size,
                  char* out,
                  size_t out_size,
                  size_t* out_len = nullptr);

bool parseChunkIndex(const uint8_t* data, size_t len, size_t* out_idx);

bool buildDeviceInfoJson(const char* serial_number,
                         const char* model_code,
                         size_t dev_b64_len,
                         size_t inter_b64_len,
                         size_t chunk_size,
                         char* out,
                         size_t out_size,
                         size_t* out_len = nullptr);

// Pure C++17 non-blocking state machine & payload assembler for BLE GATT provisioning.
class BleProvisioningController {
public:
    BleProvisioningController();

    void resetSession();

    bool onChallengeNonceWrite(const uint8_t* data, size_t len);
    bool consumePendingNonce(char* out_nonce, size_t out_size);
    void onSigningComplete(bool ok, const char* sig_b64, const char* err_detail = nullptr);

    ConfigWriteOutcome onConfigWrite(const uint8_t* data, size_t len);
    void resetConfigBuffer();
    const char* configJson() const { return config_buf_; }
    size_t configJsonLen() const { return config_len_; }

    void onConfigApplyResult(bool ok, uint32_t now_ms, const char* err_detail = nullptr);
    bool isRebootScheduled() const { return reboot_scheduled_; }
    bool shouldRebootNow(uint32_t now_ms) const;

    ProvisionState state() const { return state_; }
    const char* statusString() const { return status_buf_; }
    const char* signatureBase64() const { return signature_b64_; }

    bool consumeStatusDirty();
    bool consumeSignatureDirty();

private:
    ProvisionState state_ = ProvisionState::WAITING_CONFIG;
    char status_buf_[kMaxStatusLen]{};
    bool status_dirty_ = false;

    char pending_nonce_[kMaxNonceLen + 1U]{};
    bool sign_pending_ = false;

    char signature_b64_[kMaxSignatureB64Len]{};
    bool signature_dirty_ = false;

    char config_buf_[kMaxConfigJsonLen + 1U]{};
    size_t config_len_ = 0U;
    int config_brace_depth_ = 0;
    bool config_in_string_ = false;
    bool config_escape_ = false;

    bool reboot_scheduled_ = false;
    uint32_t reboot_scheduled_ms_ = 0UL;

    void setStatus(ProvisionState new_state, const char* err_detail = nullptr);
};

}  // namespace ble_prov
