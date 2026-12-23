#include <unity.h>

#include <cstring>

#include "ota_core.h"

namespace {

constexpr const char* kValidSha256 =
    "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
constexpr const char* kValidSha256Upper =
    "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855";
constexpr const char* kOtherSha256 =
    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

ota_core::OtaMetadata makeValidMeta(const char* title = "smarthome-node-a",
                                    const char* version = "1.1.0",
                                    uint32_t size = 900000UL,
                                    const char* checksum = kValidSha256) {
    ota_core::OtaMetadata meta{};
    if (title != nullptr) {
        std::strncpy(meta.fw_title, title, sizeof(meta.fw_title) - 1U);
        meta.has_fw_title = true;
    }
    if (version != nullptr) {
        std::strncpy(meta.fw_version, version, sizeof(meta.fw_version) - 1U);
        meta.has_fw_version = true;
    }
    meta.fw_size = size;
    meta.has_fw_size = (size > 0UL);
    if (checksum != nullptr) {
        std::strncpy(meta.fw_checksum, checksum, sizeof(meta.fw_checksum) - 1U);
        meta.has_fw_checksum = true;
    }
    std::strncpy(meta.fw_checksum_algorithm, "SHA256", sizeof(meta.fw_checksum_algorithm) - 1U);
    meta.has_fw_checksum_algorithm = true;
    return meta;
}

}  // namespace

void setUp() {}
void tearDown() {}

void test_semver_parse_and_compare() {
    ota_core::SemVer v1{};
    ota_core::SemVer v2{};
    TEST_ASSERT_TRUE(ota_core::parseSemVer("1.0.0", &v1));
    TEST_ASSERT_EQUAL_UINT16(1, v1.major);
    TEST_ASSERT_EQUAL_UINT16(0, v1.minor);
    TEST_ASSERT_EQUAL_UINT16(0, v1.patch);

    TEST_ASSERT_TRUE(ota_core::parseSemVer("v1.2.15", &v2));
    TEST_ASSERT_TRUE(ota_core::isSemVerUpgrade(v1, v2));
    TEST_ASSERT_FALSE(ota_core::isSemVerUpgrade(v2, v1));
    TEST_ASSERT_EQUAL_INT(0, ota_core::compareSemVer(v1, v1));

    // Malformed cases
    TEST_ASSERT_FALSE(ota_core::parseSemVer("01.0.0", &v1));
    TEST_ASSERT_FALSE(ota_core::parseSemVer("1.2", &v1));
    TEST_ASSERT_FALSE(ota_core::parseSemVer("1.2.3-beta", &v1));
    TEST_ASSERT_FALSE(ota_core::parseSemVer("70000.0.0", &v1));
    TEST_ASSERT_FALSE(ota_core::parseSemVer("", &v1));
}

void test_sha256_hex_validation_and_constant_time_eq() {
    TEST_ASSERT_TRUE(ota_core::isValidSha256Hex(kValidSha256));
    TEST_ASSERT_TRUE(ota_core::isValidSha256Hex(kValidSha256Upper));
    TEST_ASSERT_TRUE(ota_core::constantTimeHexEquals(kValidSha256, kValidSha256Upper));
    TEST_ASSERT_FALSE(ota_core::constantTimeHexEquals(kValidSha256, kOtherSha256));
    TEST_ASSERT_FALSE(ota_core::isValidSha256Hex("abc"));
    TEST_ASSERT_FALSE(ota_core::isValidSha256Hex(
        "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"));

    uint8_t digest[32]{};
    digest[0] = 0x0A;
    digest[31] = 0xFF;
    char hex_out[65]{};
    ota_core::digestToLowerHex(digest, hex_out);
    TEST_ASSERT_EQUAL_CHAR('0', hex_out[0]);
    TEST_ASSERT_EQUAL_CHAR('a', hex_out[1]);
    TEST_ASSERT_EQUAL_CHAR('f', hex_out[62]);
    TEST_ASSERT_EQUAL_CHAR('f', hex_out[63]);
    TEST_ASSERT_EQUAL_UINT(64, std::strlen(hex_out));
}

void test_url_and_host_builders() {
    char http_host[64]{};
    ota_core::deriveHttpHostFromMqttHost("mqtt.thingsboard.cloud", http_host, sizeof(http_host));
    TEST_ASSERT_EQUAL_STRING("thingsboard.cloud", http_host);

    ota_core::deriveHttpHostFromMqttHost("broker.taika.id.vn", http_host, sizeof(http_host));
    TEST_ASSERT_EQUAL_STRING("thingsboard.taika.id.vn", http_host);

    ota_core::deriveHttpHostFromMqttHost("wss://broker.taika.id.vn/", http_host, sizeof(http_host));
    TEST_ASSERT_EQUAL_STRING("thingsboard.taika.id.vn", http_host);

    ota_core::deriveHttpHostFromMqttHost("192.168.1.50", http_host, sizeof(http_host));
    TEST_ASSERT_EQUAL_STRING("192.168.1.50", http_host);

    char path[256]{};
    TEST_ASSERT_TRUE(ota_core::buildThingsBoardFirmwarePath(
        "tok123", "smarthome-node-a", "1.1.0", path, sizeof(path)));
    TEST_ASSERT_EQUAL_STRING(
        "/api/v1/tok123/firmware?title=smarthome-node-a&version=1.1.0", path);

    TEST_ASSERT_TRUE(ota_core::buildThingsBoardFirmwarePath(
        "tok123", "node a+1", "1.1.0", path, sizeof(path)));
    TEST_ASSERT_EQUAL_STRING(
        "/api/v1/tok123/firmware?title=node%20a%2B1&version=1.1.0", path);

    TEST_ASSERT_TRUE(ota_core::isValidExternalFirmwareUrl("https://cdn.example.com/fw.bin", true));
    TEST_ASSERT_FALSE(ota_core::isValidExternalFirmwareUrl("http://cdn.example.com/fw.bin", true));
    TEST_ASSERT_TRUE(ota_core::isValidExternalFirmwareUrl("http://192.168.1.10/fw.bin", false));
    TEST_ASSERT_FALSE(ota_core::isValidExternalFirmwareUrl("https://bad url/fw.bin", true));
}

void test_ota_policy_admits_valid_upgrade_and_blocks_cross_node_and_downgrade() {
    ota_core::OtaSessionTracker tracker;
    ota_core::OtaPolicyConfig cfg{};
    cfg.expected_fw_title = "smarthome-node-a";
    cfg.current_fw_version = "1.0.0";
    cfg.max_sketch_bytes = 1966080UL;
    cfg.require_tls_for_external_url = true;

    // Empty metadata (e.g. threshold attribute update) -> no-op
    ota_core::OtaMetadata empty_meta{};
    auto res = tracker.evaluateUpdate(empty_meta, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::OtaDecision::NO_OP_EMPTY_METADATA),
                            static_cast<uint8_t>(res.decision));

    // Valid upgrade
    auto valid_meta = makeValidMeta("smarthome-node-a", "1.1.0", 1200000UL);
    res = tracker.evaluateUpdate(valid_meta, cfg, true);
    TEST_ASSERT_TRUE(res.shouldExecute());

    // Cross-node protection (node-b package sent to node-a)
    auto wrong_node = makeValidMeta("smarthome-node-b", "1.1.0", 1200000UL);
    res = tracker.evaluateUpdate(wrong_node, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::OtaDecision::REJECT_TITLE_MISMATCH),
                            static_cast<uint8_t>(res.decision));
    TEST_ASSERT_TRUE(res.shouldReportFailure());

    // Same version -> no-op
    auto same_ver = makeValidMeta("smarthome-node-a", "1.0.0", 1200000UL);
    res = tracker.evaluateUpdate(same_ver, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::OtaDecision::NO_OP_SAME_VERSION),
                            static_cast<uint8_t>(res.decision));

    // Downgrade -> rejected
    cfg.current_fw_version = "1.2.0";
    auto downgrade = makeValidMeta("smarthome-node-a", "1.1.0", 1200000UL);
    res = tracker.evaluateUpdate(downgrade, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::OtaDecision::REJECT_DOWNGRADE),
                            static_cast<uint8_t>(res.decision));
    TEST_ASSERT_TRUE(res.shouldReportFailure());
}

void test_ota_policy_checks_size_checksum_safety_and_failure_dedup() {
    ota_core::OtaSessionTracker tracker;
    ota_core::OtaPolicyConfig cfg{};
    cfg.expected_fw_title = "smarthome-node-b";
    cfg.current_fw_version = "1.0.0";
    cfg.max_sketch_bytes = 1900000UL;
    cfg.require_tls_for_external_url = true;

    // Exceeds partition
    auto too_big = makeValidMeta("smarthome-node-b", "1.1.0", 2000000UL);
    auto res = tracker.evaluateUpdate(too_big, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ota_core::OtaDecision::REJECT_SIZE_EXCEEDS_PARTITION),
        static_cast<uint8_t>(res.decision));

    // Unsupported checksum algorithm (e.g. MD5)
    auto md5_meta = makeValidMeta("smarthome-node-b", "1.1.0", 1000000UL);
    std::strncpy(md5_meta.fw_checksum_algorithm, "MD5", sizeof(md5_meta.fw_checksum_algorithm) - 1U);
    res = tracker.evaluateUpdate(md5_meta, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ota_core::OtaDecision::REJECT_UNSUPPORTED_CHECKSUM_ALG),
        static_cast<uint8_t>(res.decision));

    // Unsafe device state (e.g. alarm_on == true on Node B)
    auto valid_meta = makeValidMeta("smarthome-node-b", "1.1.0", 1000000UL);
    res = tracker.evaluateUpdate(valid_meta, cfg, false);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::OtaDecision::DEFER_UNSAFE_DEVICE_STATE),
                            static_cast<uint8_t>(res.decision));

    // Mark failed -> deduplicate same package until checksum or version changes
    tracker.markFailed(valid_meta);
    res = tracker.evaluateUpdate(valid_meta, cfg, true);
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ota_core::OtaDecision::NO_OP_ALREADY_FAILED_PACKAGE),
        static_cast<uint8_t>(res.decision));

    // New checksum for same version -> retried immediately
    auto fixed_checksum = makeValidMeta("smarthome-node-b", "1.1.0", 1000000UL, kOtherSha256);
    res = tracker.evaluateUpdate(fixed_checksum, cfg, true);
    TEST_ASSERT_TRUE(res.shouldExecute());
}

void test_boot_verify_policy_self_test_and_rollback_after_3_failures() {
    ota_core::BootVerifyRecord rec{};
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::BootAction::NORMAL_BOOT),
                            static_cast<uint8_t>(ota_core::BootVerifyPolicy::onBoot(&rec)));

    ota_core::BootVerifyPolicy::preparePendingOta(&rec, "1.0.0", "1.1.0");
    TEST_ASSERT_TRUE(rec.pending_verify);
    TEST_ASSERT_EQUAL_UINT8(0, rec.boot_attempts);

    // Boot attempts 1, 2, 3 -> AWAIT_SELF_TEST
    for (uint8_t expected = 1; expected <= 3; ++expected) {
        const auto action = ota_core::BootVerifyPolicy::onBoot(&rec, 3);
        TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::BootAction::AWAIT_SELF_TEST),
                                static_cast<uint8_t>(action));
        TEST_ASSERT_EQUAL_UINT8(expected, rec.boot_attempts);
    }

    // 4th boot (exceeded max 3 attempts) -> ROLLBACK_TO_PREVIOUS
    const auto rollback_action = ota_core::BootVerifyPolicy::onBoot(&rec, 3);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::BootAction::ROLLBACK_TO_PREVIOUS),
                            static_cast<uint8_t>(rollback_action));
    TEST_ASSERT_FALSE(rec.pending_verify);
    TEST_ASSERT_TRUE(rec.rolled_back);
    TEST_ASSERT_EQUAL_STRING("boot_self_test_rollback", rec.last_error);

    // Happy path: self-test passes on 1st boot
    ota_core::BootVerifyPolicy::preparePendingOta(&rec, "1.0.0", "1.2.0");
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ota_core::BootAction::AWAIT_SELF_TEST),
                            static_cast<uint8_t>(ota_core::BootVerifyPolicy::onBoot(&rec, 3)));
    TEST_ASSERT_TRUE(ota_core::BootVerifyPolicy::onSelfTestPassed(&rec));
    TEST_ASSERT_FALSE(rec.pending_verify);
    TEST_ASSERT_FALSE(rec.rolled_back);
    TEST_ASSERT_EQUAL_UINT8(0, rec.boot_attempts);
}

int main() {
    UNITY_BEGIN();
    RUN_TEST(test_semver_parse_and_compare);
    RUN_TEST(test_sha256_hex_validation_and_constant_time_eq);
    RUN_TEST(test_url_and_host_builders);
    RUN_TEST(test_ota_policy_admits_valid_upgrade_and_blocks_cross_node_and_downgrade);
    RUN_TEST(test_ota_policy_checks_size_checksum_safety_and_failure_dedup);
    RUN_TEST(test_boot_verify_policy_self_test_and_rollback_after_3_failures);
    return UNITY_END();
}
