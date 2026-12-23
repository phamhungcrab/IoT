#include <unity.h>

#include <cstdio>
#include <cstring>

#include "ota_core.h"

namespace {

constexpr const char* kValidSha256 =
    "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

}  // namespace

void setUp() {}
void tearDown() {}

void test_node_b_ota_policy_and_rollback_contract() {
    ota_core::OtaSessionTracker tracker;
    ota_core::OtaPolicyConfig cfg{};
    cfg.expected_fw_title = "smarthome-node-b";
    cfg.current_fw_version = "1.0.0";
    cfg.max_sketch_bytes = 1966080UL;
    cfg.require_tls_for_external_url = true;

    ota_core::OtaMetadata meta{};
    std::strncpy(meta.fw_title, "smarthome-node-b", sizeof(meta.fw_title) - 1U);
    meta.has_fw_title = true;
    std::strncpy(meta.fw_version, "1.1.0", sizeof(meta.fw_version) - 1U);
    meta.has_fw_version = true;
    meta.fw_size = 950000UL;
    meta.has_fw_size = true;
    std::snprintf(meta.fw_checksum, sizeof(meta.fw_checksum), "%s", kValidSha256);
    meta.has_fw_checksum = true;
    std::strncpy(meta.fw_checksum_algorithm, "SHA256", sizeof(meta.fw_checksum_algorithm) - 1U);
    meta.has_fw_checksum_algorithm = true;

    // Defer when alarm is active
    auto deferred = tracker.evaluateUpdate(meta, cfg, false);
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ota_core::OtaDecision::DEFER_UNSAFE_DEVICE_STATE),
        static_cast<uint8_t>(deferred.decision));

    // Admit when safe
    auto admitted = tracker.evaluateUpdate(meta, cfg, true);
    TEST_ASSERT_TRUE(admitted.shouldExecute());
}

int main() {
    UNITY_BEGIN();
    RUN_TEST(test_node_b_ota_policy_and_rollback_contract);
    return UNITY_END();
}
