#pragma once

#include <cstddef>
#include <cstdint>

namespace ota_core {

struct SemVer {
    uint16_t major = 0U;
    uint16_t minor = 0U;
    uint16_t patch = 0U;
};

enum class OtaState : uint8_t {
    IDLE = 0,
    DOWNLOADING = 1,
    DOWNLOADED = 2,
    VERIFIED = 3,
    UPDATING = 4,
    UPDATED = 5,
    FAILED = 6
};

enum class OtaDecision : uint8_t {
    ADMIT_UPDATE = 0,
    NO_OP_EMPTY_METADATA = 1,
    NO_OP_SAME_VERSION = 2,
    NO_OP_ALREADY_FAILED_PACKAGE = 3,
    REJECT_TITLE_MISMATCH = 4,
    REJECT_INVALID_VERSION = 5,
    REJECT_DOWNGRADE = 6,
    REJECT_UNSUPPORTED_CHECKSUM_ALG = 7,
    REJECT_INVALID_CHECKSUM_HEX = 8,
    REJECT_INVALID_SIZE = 9,
    REJECT_SIZE_EXCEEDS_PARTITION = 10,
    REJECT_INVALID_URL = 11,
    DEFER_UNSAFE_DEVICE_STATE = 12
};

struct OtaMetadata {
    static constexpr size_t kMaxTitleLen = 63U;
    static constexpr size_t kMaxVersionLen = 23U;
    static constexpr size_t kMaxChecksumLen = 64U;
    static constexpr size_t kMaxAlgLen = 15U;
    static constexpr size_t kMaxUrlLen = 255U;
    static constexpr size_t kMaxTagLen = 63U;

    char fw_title[kMaxTitleLen + 1]{};
    char fw_version[kMaxVersionLen + 1]{};
    uint32_t fw_size = 0UL;
    char fw_checksum[kMaxChecksumLen + 1]{};
    char fw_checksum_algorithm[kMaxAlgLen + 1]{};
    char fw_url[kMaxUrlLen + 1]{};
    char fw_tag[kMaxTagLen + 1]{};

    bool has_fw_title = false;
    bool has_fw_version = false;
    bool has_fw_size = false;
    bool has_fw_checksum = false;
    bool has_fw_checksum_algorithm = false;
    bool has_fw_url = false;
    bool has_fw_tag = false;
};

struct OtaPolicyConfig {
    const char* expected_fw_title = nullptr;
    const char* current_fw_version = nullptr;
    uint32_t max_sketch_bytes = 0UL;
    bool require_tls_for_external_url = true;
};

struct OtaEvaluateResult {
    OtaDecision decision = OtaDecision::NO_OP_EMPTY_METADATA;
    SemVer target_semver{};
    char reason[48]{};

    bool shouldExecute() const { return decision == OtaDecision::ADMIT_UPDATE; }
    bool shouldReportFailure() const {
        return decision >= OtaDecision::REJECT_TITLE_MISMATCH;
    }
};

class OtaSessionTracker {
public:
    OtaEvaluateResult evaluateUpdate(const OtaMetadata& meta,
                                     const OtaPolicyConfig& cfg,
                                     bool device_safe_for_ota) const;

    void markFailed(const OtaMetadata& meta);
    void clearFailed();

    bool hasFailedRecord() const { return has_failed_; }

private:
    bool has_failed_ = false;
    char failed_title_[OtaMetadata::kMaxTitleLen + 1]{};
    char failed_version_[OtaMetadata::kMaxVersionLen + 1]{};
    char failed_checksum_[OtaMetadata::kMaxChecksumLen + 1]{};
};

struct BootVerifyRecord {
    static constexpr size_t kMaxVersionLen = 23U;
    static constexpr size_t kMaxErrorLen = 63U;

    bool pending_verify = false;
    uint8_t boot_attempts = 0U;
    bool rolled_back = false;
    char target_version[kMaxVersionLen + 1]{};
    char previous_version[kMaxVersionLen + 1]{};
    char last_error[kMaxErrorLen + 1]{};
};

enum class BootAction : uint8_t {
    NORMAL_BOOT = 0,
    AWAIT_SELF_TEST = 1,
    ROLLBACK_TO_PREVIOUS = 2
};

class BootVerifyPolicy {
public:
    static constexpr uint8_t kDefaultMaxBootAttempts = 3U;

    static void preparePendingOta(BootVerifyRecord* record,
                                  const char* previous_ver,
                                  const char* target_ver);

    static BootAction onBoot(BootVerifyRecord* record,
                             uint8_t max_attempts = kDefaultMaxBootAttempts);

    static bool onSelfTestPassed(BootVerifyRecord* record);
};

const char* otaStateToString(OtaState state);
const char* otaDecisionToString(OtaDecision decision);

bool parseSemVer(const char* version_str, SemVer* out_ver);
int compareSemVer(const SemVer& lhs, const SemVer& rhs);
bool isSemVerUpgrade(const SemVer& current, const SemVer& target);

bool isValidSha256Hex(const char* hex);
bool constantTimeHexEquals(const char* lhs_hex, const char* rhs_hex);
void digestToLowerHex(const uint8_t digest[32], char out_hex[65]);

bool isSupportedChecksumAlgorithm(const char* alg);
bool isValidExternalFirmwareUrl(const char* url, bool require_https);

bool urlEncodeComponent(const char* input, char* out_buf, size_t out_size);
bool buildThingsBoardFirmwarePath(const char* access_token,
                                  const char* fw_title,
                                  const char* fw_version,
                                  char* out_path,
                                  size_t out_size);

void deriveHttpHostFromMqttHost(const char* mqtt_host,
                                char* out_http_host,
                                size_t out_size);

}  // namespace ota_core
