#include <unity.h>

#include <cstring>

#include "ble_provisioning_protocol.h"

namespace {

using ble_prov::BleProvisioningController;
using ble_prov::ConfigWriteOutcome;
using ble_prov::ProvisionState;
using ble_prov::buildDeviceInfoJson;
using ble_prov::chunkCount;
using ble_prov::extractChunk;
using ble_prov::parseChunkIndex;

void test_chunk_count_and_extract() {
    char sample[910]{};
    for (size_t i = 0U; i < 908U; ++i) {
        sample[i] = static_cast<char>('A' + (i % 26U));
    }
    sample[908] = '\0';

    TEST_ASSERT_EQUAL_UINT(0U, chunkCount(0U, 400U));
    TEST_ASSERT_EQUAL_UINT(3U, chunkCount(908U, 400U));

    char out[401]{};
    size_t out_len = 0U;
    TEST_ASSERT_TRUE(extractChunk(sample, 908U, 0U, 400U, out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_UINT(400U, out_len);
    TEST_ASSERT_EQUAL_INT(0, std::memcmp(out, sample, 400U));

    TEST_ASSERT_TRUE(extractChunk(sample, 908U, 1U, 400U, out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_UINT(400U, out_len);
    TEST_ASSERT_EQUAL_INT(0, std::memcmp(out, sample + 400U, 400U));

    TEST_ASSERT_TRUE(extractChunk(sample, 908U, 2U, 400U, out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_UINT(108U, out_len);
    TEST_ASSERT_EQUAL_INT(0, std::memcmp(out, sample + 800U, 108U));

    TEST_ASSERT_FALSE(extractChunk(sample, 908U, 3U, 400U, out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_UINT(0U, out_len);
    TEST_ASSERT_EQUAL_STRING("", out);
}

void test_parse_chunk_index_ascii_and_binary() {
    size_t idx = 99U;

    const uint8_t ascii_zero[] = {'0'};
    TEST_ASSERT_TRUE(parseChunkIndex(ascii_zero, sizeof(ascii_zero), &idx));
    TEST_ASSERT_EQUAL_UINT(0U, idx);

    const uint8_t ascii_two_ws[] = {' ', '2', '\n'};
    TEST_ASSERT_TRUE(parseChunkIndex(ascii_two_ws, sizeof(ascii_two_ws), &idx));
    TEST_ASSERT_EQUAL_UINT(2U, idx);

    const uint8_t bin_one[] = {0x01U};
    TEST_ASSERT_TRUE(parseChunkIndex(bin_one, sizeof(bin_one), &idx));
    TEST_ASSERT_EQUAL_UINT(1U, idx);

    const uint8_t bad_alpha[] = {'a', 'b'};
    TEST_ASSERT_FALSE(parseChunkIndex(bad_alpha, sizeof(bad_alpha), &idx));
    TEST_ASSERT_FALSE(parseChunkIndex(nullptr, 0U, &idx));
}

void test_build_device_info_json() {
    char json[256]{};
    size_t len = 0U;
    TEST_ASSERT_TRUE(buildDeviceInfoJson(
        "node-a", "ENV_NODE_V1", 908U, 896U, 400U, json, sizeof(json), &len));
    TEST_ASSERT_EQUAL_STRING(
        "{\"v\":1,\"sn\":\"node-a\",\"mc\":\"ENV_NODE_V1\","
        "\"dev_len\":908,\"inter_len\":896,\"chunk\":400,"
        "\"dev_chunks\":3,\"inter_chunks\":3}",
        json);
    TEST_ASSERT_EQUAL_UINT(std::strlen(json), len);
}

void test_challenge_signing_state_machine() {
    BleProvisioningController ctrl;
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ProvisionState::WAITING_CONFIG),
                            static_cast<uint8_t>(ctrl.state()));
    TEST_ASSERT_EQUAL_STRING("WAITING_CONFIG", ctrl.statusString());

    const char* nonce = "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d\n";
    TEST_ASSERT_TRUE(
        ctrl.onChallengeNonceWrite(reinterpret_cast<const uint8_t*>(nonce), std::strlen(nonce)));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ProvisionState::SIGNING),
                            static_cast<uint8_t>(ctrl.state()));
    TEST_ASSERT_TRUE(ctrl.consumeStatusDirty());

    char out_nonce[129]{};
    TEST_ASSERT_TRUE(ctrl.consumePendingNonce(out_nonce, sizeof(out_nonce)));
    TEST_ASSERT_EQUAL_STRING("9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d", out_nonce);
    TEST_ASSERT_FALSE(ctrl.consumePendingNonce(out_nonce, sizeof(out_nonce)));

    ctrl.onSigningComplete(true, "MEUCIQDxSig==");
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(ProvisionState::SIGNED),
                            static_cast<uint8_t>(ctrl.state()));
    TEST_ASSERT_EQUAL_STRING("SIGNED", ctrl.statusString());
    TEST_ASSERT_EQUAL_STRING("MEUCIQDxSig==", ctrl.signatureBase64());
    TEST_ASSERT_TRUE(ctrl.consumeSignatureDirty());
    TEST_ASSERT_TRUE(ctrl.consumeStatusDirty());
}

void test_config_write_single_chunked_and_reboot_rollover() {
    BleProvisioningController ctrl;

    const char* p1 = "{\"wifi_ssid\":\"HomeNet\",\"wifi_password\":\"p}ass\",";
    const char* p2 = "\"mqtt_host\":\"mqtt.thingsboard.cloud\",\"mqtt_port\":8883,\"access_token\":\"tok_abc\"}";

    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ConfigWriteOutcome::NEED_MORE),
        static_cast<uint8_t>(ctrl.onConfigWrite(reinterpret_cast<const uint8_t*>(p1), std::strlen(p1))));
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ConfigWriteOutcome::READY),
        static_cast<uint8_t>(ctrl.onConfigWrite(reinterpret_cast<const uint8_t*>(p2), std::strlen(p2))));
    TEST_ASSERT_EQUAL_UINT(std::strlen(p1) + std::strlen(p2), ctrl.configJsonLen());

    const uint32_t near_wrap = 0xFFFFFF00UL;
    ctrl.onConfigApplyResult(true, near_wrap);
    TEST_ASSERT_TRUE(ctrl.isRebootScheduled());
    TEST_ASSERT_EQUAL_STRING("SAVED_REBOOTING", ctrl.statusString());
    TEST_ASSERT_FALSE(ctrl.shouldRebootNow(0xFFFFFFFFUL));  // +255ms
    TEST_ASSERT_FALSE(ctrl.shouldRebootNow(243UL));         // +499ms across wrap
    TEST_ASSERT_TRUE(ctrl.shouldRebootNow(244UL));          // +500ms across wrap

    // Further writes rejected once reboot scheduled
    const char* extra = "{\"access_token\":\"x\"}";
    TEST_ASSERT_EQUAL_UINT8(
        static_cast<uint8_t>(ConfigWriteOutcome::INVALID),
        static_cast<uint8_t>(
            ctrl.onConfigWrite(reinterpret_cast<const uint8_t*>(extra), std::strlen(extra))));
}

}  // namespace

void setUp(void) {}
void tearDown(void) {}

int main(int, char**) {
    UNITY_BEGIN();
    RUN_TEST(test_chunk_count_and_extract);
    RUN_TEST(test_parse_chunk_index_ascii_and_binary);
    RUN_TEST(test_build_device_info_json);
    RUN_TEST(test_challenge_signing_state_machine);
    RUN_TEST(test_config_write_single_chunked_and_reboot_rollover);
    return UNITY_END();
}
