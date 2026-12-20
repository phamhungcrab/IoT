#include "ota_core.h"

#include <cctype>
#include <cstdio>
#include <cstring>

namespace ota_core {
namespace {

void copyBounded(char* dst, size_t dst_size, const char* src) {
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

bool equalsIgnoreCase(const char* a, const char* b) {
    if (a == nullptr || b == nullptr) {
        return false;
    }
    while (*a != '\0' && *b != '\0') {
        const char ca = static_cast<char>(std::tolower(static_cast<unsigned char>(*a)));
        const char cb = static_cast<char>(std::tolower(static_cast<unsigned char>(*b)));
        if (ca != cb) {
            return false;
        }
        ++a;
        ++b;
    }
    return (*a == '\0') && (*b == '\0');
}

bool startsWithIgnoreCase(const char* str, const char* prefix) {
    if (str == nullptr || prefix == nullptr) {
        return false;
    }
    while (*prefix != '\0') {
        if (*str == '\0') {
            return false;
        }
        const char cs = static_cast<char>(std::tolower(static_cast<unsigned char>(*str)));
        const char cp = static_cast<char>(std::tolower(static_cast<unsigned char>(*prefix)));
        if (cs != cp) {
            return false;
        }
        ++str;
        ++prefix;
    }
    return true;
}

bool parseUInt16Segment(const char*& p, uint16_t* out_val) {
    if (p == nullptr || !std::isdigit(static_cast<unsigned char>(*p))) {
        return false;
    }
    // Reject leading zeros on multi-digit segments (e.g. "01").
    if (*p == '0' && std::isdigit(static_cast<unsigned char>(p[1]))) {
        return false;
    }
    uint32_t acc = 0UL;
    while (std::isdigit(static_cast<unsigned char>(*p))) {
        acc = (acc * 10UL) + static_cast<uint32_t>(*p - '0');
        if (acc > 65535UL) {
            return false;
        }
        ++p;
    }
    *out_val = static_cast<uint16_t>(acc);
    return true;
}

int hexNibble(char c) {
    if (c >= '0' && c <= '9') {
        return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
        return 10 + (c - 'a');
    }
    if (c >= 'A' && c <= 'F') {
        return 10 + (c - 'A');
    }
    return -1;
}

bool isUnreservedUrlChar(char c) {
    const unsigned char uc = static_cast<unsigned char>(c);
    if (std::isalnum(uc) != 0) {
        return true;
    }
    return (c == '-' || c == '_' || c == '.' || c == '~');
}

OtaEvaluateResult makeResult(OtaDecision decision, const char* reason) {
    OtaEvaluateResult res{};
    res.decision = decision;
    copyBounded(res.reason, sizeof(res.reason), reason);
    return res;
}

}  // namespace

const char* otaStateToString(OtaState state) {
    switch (state) {
        case OtaState::IDLE:
            return "IDLE";
        case OtaState::DOWNLOADING:
            return "DOWNLOADING";
        case OtaState::DOWNLOADED:
            return "DOWNLOADED";
        case OtaState::VERIFIED:
            return "VERIFIED";
        case OtaState::UPDATING:
            return "UPDATING";
        case OtaState::UPDATED:
            return "UPDATED";
        case OtaState::FAILED:
            return "FAILED";
    }
    return "IDLE";
}

const char* otaDecisionToString(OtaDecision decision) {
    switch (decision) {
        case OtaDecision::ADMIT_UPDATE:
            return "admit_update";
        case OtaDecision::NO_OP_EMPTY_METADATA:
            return "empty_metadata";
        case OtaDecision::NO_OP_SAME_VERSION:
            return "same_version";
        case OtaDecision::NO_OP_ALREADY_FAILED_PACKAGE:
            return "already_failed_package";
        case OtaDecision::REJECT_TITLE_MISMATCH:
            return "title_mismatch";
        case OtaDecision::REJECT_INVALID_VERSION:
            return "invalid_version";
        case OtaDecision::REJECT_DOWNGRADE:
            return "downgrade_rejected";
        case OtaDecision::REJECT_UNSUPPORTED_CHECKSUM_ALG:
            return "unsupported_checksum_alg";
        case OtaDecision::REJECT_INVALID_CHECKSUM_HEX:
            return "invalid_checksum";
        case OtaDecision::REJECT_INVALID_SIZE:
            return "invalid_fw_size";
        case OtaDecision::REJECT_SIZE_EXCEEDS_PARTITION:
            return "fw_size_exceeds_partition";
        case OtaDecision::REJECT_INVALID_URL:
            return "invalid_fw_url";
        case OtaDecision::DEFER_UNSAFE_DEVICE_STATE:
            return "deferred_unsafe_state";
    }
    return "unknown";
}

bool parseSemVer(const char* version_str, SemVer* out_ver) {
    if (version_str == nullptr || out_ver == nullptr) {
        return false;
    }
    const char* p = version_str;
    if (*p == 'v' || *p == 'V') {
        ++p;
    }

    SemVer parsed{};
    if (!parseUInt16Segment(p, &parsed.major) || *p != '.') {
        return false;
    }
    ++p;
    if (!parseUInt16Segment(p, &parsed.minor) || *p != '.') {
        return false;
    }
    ++p;
    if (!parseUInt16Segment(p, &parsed.patch) || *p != '\0') {
        return false;
    }

    *out_ver = parsed;
    return true;
}

int compareSemVer(const SemVer& lhs, const SemVer& rhs) {
    if (lhs.major != rhs.major) {
        return (lhs.major < rhs.major) ? -1 : 1;
    }
    if (lhs.minor != rhs.minor) {
        return (lhs.minor < rhs.minor) ? -1 : 1;
    }
    if (lhs.patch != rhs.patch) {
        return (lhs.patch < rhs.patch) ? -1 : 1;
    }
    return 0;
}

bool isSemVerUpgrade(const SemVer& current, const SemVer& target) {
    return compareSemVer(target, current) > 0;
}

bool isValidSha256Hex(const char* hex) {
    if (hex == nullptr) {
        return false;
    }
    size_t len = 0U;
    while (hex[len] != '\0') {
        if (hexNibble(hex[len]) < 0) {
            return false;
        }
        ++len;
        if (len > 64U) {
            return false;
        }
    }
    return len == 64U;
}

bool constantTimeHexEquals(const char* lhs_hex, const char* rhs_hex) {
    if (!isValidSha256Hex(lhs_hex) || !isValidSha256Hex(rhs_hex)) {
        return false;
    }
    unsigned int diff = 0U;
    for (size_t i = 0U; i < 64U; ++i) {
        const int a = hexNibble(lhs_hex[i]);
        const int b = hexNibble(rhs_hex[i]);
        diff |= static_cast<unsigned int>(a ^ b);
    }
    return diff == 0U;
}

void digestToLowerHex(const uint8_t digest[32], char out_hex[65]) {
    static constexpr char kHex[] = "0123456789abcdef";
    if (digest == nullptr || out_hex == nullptr) {
        return;
    }
    for (size_t i = 0U; i < 32U; ++i) {
        out_hex[i * 2U] = kHex[(digest[i] >> 4U) & 0x0FU];
        out_hex[i * 2U + 1U] = kHex[digest[i] & 0x0FU];
    }
    out_hex[64] = '\0';
}

bool isSupportedChecksumAlgorithm(const char* alg) {
    if (alg == nullptr) {
        return false;
    }
    return equalsIgnoreCase(alg, "SHA256") || equalsIgnoreCase(alg, "SHA-256");
}

bool isValidExternalFirmwareUrl(const char* url, bool require_https) {
    if (url == nullptr || url[0] == '\0') {
        return false;
    }
    if (std::strlen(url) > OtaMetadata::kMaxUrlLen) {
        return false;
    }
    for (const char* p = url; *p != '\0'; ++p) {
        if (*p == ' ' || *p == '\r' || *p == '\n' || *p == '\t') {
            return false;
        }
    }
    if (startsWithIgnoreCase(url, "https://")) {
        return std::strlen(url) > 8U;
    }
    if (!require_https && startsWithIgnoreCase(url, "http://")) {
        return std::strlen(url) > 7U;
    }
    return false;
}

bool urlEncodeComponent(const char* input, char* out_buf, size_t out_size) {
    static constexpr char kHex[] = "0123456789ABCDEF";
    if (input == nullptr || out_buf == nullptr || out_size == 0U) {
        return false;
    }
    size_t pos = 0U;
    for (const char* p = input; *p != '\0'; ++p) {
        if (isUnreservedUrlChar(*p)) {
            if (pos + 1U >= out_size) {
                out_buf[0] = '\0';
                return false;
            }
            out_buf[pos++] = *p;
        } else {
            if (pos + 3U >= out_size) {
                out_buf[0] = '\0';
                return false;
            }
            const unsigned char uc = static_cast<unsigned char>(*p);
            out_buf[pos++] = '%';
            out_buf[pos++] = kHex[(uc >> 4U) & 0x0FU];
            out_buf[pos++] = kHex[uc & 0x0FU];
        }
    }
    out_buf[pos] = '\0';
    return true;
}

bool buildThingsBoardFirmwarePath(const char* access_token,
                                  const char* fw_title,
                                  const char* fw_version,
                                  char* out_path,
                                  size_t out_size) {
    if (access_token == nullptr || access_token[0] == '\0' ||
        fw_title == nullptr || fw_title[0] == '\0' ||
        fw_version == nullptr || fw_version[0] == '\0' ||
        out_path == nullptr || out_size == 0U) {
        return false;
    }

    char enc_token[160]{};
    char enc_title[192]{};
    char enc_version[72]{};
    if (!urlEncodeComponent(access_token, enc_token, sizeof(enc_token)) ||
        !urlEncodeComponent(fw_title, enc_title, sizeof(enc_title)) ||
        !urlEncodeComponent(fw_version, enc_version, sizeof(enc_version))) {
        out_path[0] = '\0';
        return false;
    }

    const int written = std::snprintf(out_path,
                                      out_size,
                                      "/api/v1/%s/firmware?title=%s&version=%s",
                                      enc_token,
                                      enc_title,
                                      enc_version);
    if (written <= 0 || static_cast<size_t>(written) >= out_size) {
        out_path[0] = '\0';
        return false;
    }
    return true;
}

void deriveHttpHostFromMqttHost(const char* mqtt_host,
                                char* out_http_host,
                                size_t out_size) {
    if (out_http_host == nullptr || out_size == 0U) {
        return;
    }
    if (mqtt_host == nullptr || mqtt_host[0] == '\0') {
        copyBounded(out_http_host, out_size, "thingsboard.cloud");
        return;
    }

    const char* host_start = mqtt_host;
    if (startsWithIgnoreCase(host_start, "wss://")) {
        host_start += 6U;
    } else if (startsWithIgnoreCase(host_start, "ws://")) {
        host_start += 5U;
    } else if (startsWithIgnoreCase(host_start, "mqtts://")) {
        host_start += 8U;
    } else if (startsWithIgnoreCase(host_start, "mqtt://")) {
        host_start += 7U;
    }

    char clean_host[129]{};
    size_t len = 0U;
    while (host_start[len] != '\0' && host_start[len] != ':' && host_start[len] != '/' &&
           len + 1U < sizeof(clean_host)) {
        clean_host[len] = host_start[len];
        ++len;
    }
    clean_host[len] = '\0';

    if (clean_host[0] == '\0') {
        copyBounded(out_http_host, out_size, "thingsboard.cloud");
        return;
    }
    if (equalsIgnoreCase(clean_host, "mqtt.thingsboard.cloud") ||
        equalsIgnoreCase(clean_host, "tb.thingsboard.cloud")) {
        copyBounded(out_http_host, out_size, "thingsboard.cloud");
        return;
    }
    if (equalsIgnoreCase(clean_host, "broker.taika.id.vn")) {
        copyBounded(out_http_host, out_size, "thingsboard.taika.id.vn");
        return;
    }
    copyBounded(out_http_host, out_size, clean_host);
}

OtaEvaluateResult OtaSessionTracker::evaluateUpdate(const OtaMetadata& meta,
                                                    const OtaPolicyConfig& cfg,
                                                    bool device_safe_for_ota) const {
    if (!meta.has_fw_title && !meta.has_fw_version) {
        return makeResult(OtaDecision::NO_OP_EMPTY_METADATA, "empty_metadata");
    }

    if (!meta.has_fw_title || cfg.expected_fw_title == nullptr ||
        std::strcmp(meta.fw_title, cfg.expected_fw_title) != 0) {
        return makeResult(OtaDecision::REJECT_TITLE_MISMATCH, "fw_title_mismatch");
    }

    SemVer current_ver{};
    SemVer target_ver{};
    if (!parseSemVer(cfg.current_fw_version, &current_ver) ||
        !meta.has_fw_version ||
        !parseSemVer(meta.fw_version, &target_ver)) {
        return makeResult(OtaDecision::REJECT_INVALID_VERSION, "invalid_semver");
    }

    const int cmp = compareSemVer(target_ver, current_ver);
    if (cmp == 0) {
        return makeResult(OtaDecision::NO_OP_SAME_VERSION, "already_running_version");
    }
    if (cmp < 0) {
        return makeResult(OtaDecision::REJECT_DOWNGRADE, "downgrade_rejected");
    }

    if (!meta.has_fw_checksum_algorithm ||
        !isSupportedChecksumAlgorithm(meta.fw_checksum_algorithm)) {
        return makeResult(OtaDecision::REJECT_UNSUPPORTED_CHECKSUM_ALG, "unsupported_checksum_alg");
    }

    if (!meta.has_fw_checksum || !isValidSha256Hex(meta.fw_checksum)) {
        return makeResult(OtaDecision::REJECT_INVALID_CHECKSUM_HEX, "invalid_sha256_checksum");
    }

    if (!meta.has_fw_size || meta.fw_size == 0UL) {
        return makeResult(OtaDecision::REJECT_INVALID_SIZE, "invalid_fw_size");
    }

    if (cfg.max_sketch_bytes > 0UL && meta.fw_size > cfg.max_sketch_bytes) {
        return makeResult(OtaDecision::REJECT_SIZE_EXCEEDS_PARTITION, "fw_size_exceeds_partition");
    }

    if (meta.has_fw_url && meta.fw_url[0] != '\0' &&
        !isValidExternalFirmwareUrl(meta.fw_url, cfg.require_tls_for_external_url)) {
        return makeResult(OtaDecision::REJECT_INVALID_URL, "invalid_fw_url");
    }

    if (has_failed_ &&
        std::strcmp(failed_title_, meta.fw_title) == 0 &&
        std::strcmp(failed_version_, meta.fw_version) == 0 &&
        constantTimeHexEquals(failed_checksum_, meta.fw_checksum)) {
        return makeResult(OtaDecision::NO_OP_ALREADY_FAILED_PACKAGE, "already_failed_package");
    }

    if (!device_safe_for_ota) {
        return makeResult(OtaDecision::DEFER_UNSAFE_DEVICE_STATE, "deferred_unsafe_state");
    }

    OtaEvaluateResult ok = makeResult(OtaDecision::ADMIT_UPDATE, "none");
    ok.target_semver = target_ver;
    return ok;
}

void OtaSessionTracker::markFailed(const OtaMetadata& meta) {
    has_failed_ = true;
    copyBounded(failed_title_, sizeof(failed_title_), meta.fw_title);
    copyBounded(failed_version_, sizeof(failed_version_), meta.fw_version);
    copyBounded(failed_checksum_, sizeof(failed_checksum_), meta.fw_checksum);
}

void OtaSessionTracker::clearFailed() {
    has_failed_ = false;
    failed_title_[0] = '\0';
    failed_version_[0] = '\0';
    failed_checksum_[0] = '\0';
}

void BootVerifyPolicy::preparePendingOta(BootVerifyRecord* record,
                                         const char* previous_ver,
                                         const char* target_ver) {
    if (record == nullptr) {
        return;
    }
    record->pending_verify = true;
    record->boot_attempts = 0U;
    record->rolled_back = false;
    copyBounded(record->previous_version, sizeof(record->previous_version), previous_ver);
    copyBounded(record->target_version, sizeof(record->target_version), target_ver);
    record->last_error[0] = '\0';
}

BootAction BootVerifyPolicy::onBoot(BootVerifyRecord* record, uint8_t max_attempts) {
    if (record == nullptr || !record->pending_verify) {
        return BootAction::NORMAL_BOOT;
    }
    const uint8_t effective_max = (max_attempts == 0U) ? 1U : max_attempts;
    if (record->boot_attempts >= effective_max) {
        record->pending_verify = false;
        record->boot_attempts = 0U;
        record->rolled_back = true;
        copyBounded(record->last_error, sizeof(record->last_error), "boot_self_test_rollback");
        return BootAction::ROLLBACK_TO_PREVIOUS;
    }
    ++record->boot_attempts;
    return BootAction::AWAIT_SELF_TEST;
}

bool BootVerifyPolicy::onSelfTestPassed(BootVerifyRecord* record) {
    if (record == nullptr || !record->pending_verify) {
        return false;
    }
    record->pending_verify = false;
    record->boot_attempts = 0U;
    record->rolled_back = false;
    record->last_error[0] = '\0';
    return true;
}

}  // namespace ota_core
