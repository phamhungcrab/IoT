#include <unity.h>

#include <cstring>
#include <string>

#include "tb_provisioning.h"

using tb_auth::AuthPhase;
using tb_auth::CredentialSource;
using tb_auth::ICredentialStore;
using tb_auth::ProvisioningConfig;
using tb_auth::ProvisioningManager;

namespace {

class InMemoryCredentialStore final : public ICredentialStore {
public:
    std::string device_name;
    std::string access_token;
    bool fail_save = false;
    uint32_t load_calls = 0UL;
    uint32_t save_calls = 0UL;
    uint32_t clear_calls = 0UL;

    bool load(char* out_device_name,
              size_t device_name_size,
              char* out_access_token,
              size_t access_token_size) override {
        ++load_calls;
        if (out_device_name != nullptr && device_name_size > 0U) {
            std::strncpy(out_device_name, device_name.c_str(), device_name_size - 1U);
            out_device_name[device_name_size - 1U] = '\0';
        }
        if (out_access_token != nullptr && access_token_size > 0U) {
            std::strncpy(out_access_token, access_token.c_str(), access_token_size - 1U);
            out_access_token[access_token_size - 1U] = '\0';
        }
        return !access_token.empty();
    }

    bool save(const char* dev_name, const char* token) override {
        ++save_calls;
        if (fail_save) {
            return false;
        }
        device_name = (dev_name != nullptr) ? dev_name : "";
        access_token = (token != nullptr) ? token : "";
        return true;
    }

    bool clear() override {
        ++clear_calls;
        device_name.clear();
        access_token.clear();
        return true;
    }
};

ProvisioningConfig makeValidProvisionConfig() {
    ProvisioningConfig cfg;
    cfg.device_name = "nhom9-smarthome-node-a";
    cfg.provision_key = "prov_key_123456";
    cfg.provision_secret = "prov_secret_abcdef";
    cfg.fallback_access_token = "NODE_A_ACCESS_TOKEN";  // Placeholder must be ignored
    cfg.subscribe_settle_ms = 150UL;
    cfg.response_timeout_ms = 10000UL;
    cfg.backoff_initial_ms = 2000UL;
    cfg.backoff_max_ms = 16000UL;
    return cfg;
}

void test_first_boot_provision_success_persists_token_and_reboots_directly() {
    InMemoryCredentialStore store;
    ProvisioningManager mgr;
    const ProvisioningConfig cfg = makeValidProvisionConfig();

    mgr.begin(cfg, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::NEED_PROVISION),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.hasAccessToken());
    TEST_ASSERT_TRUE(mgr.canAttemptProvision(100UL));

    mgr.onProvisionConnected(100UL);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::PROVISION_WAIT_SUB_DELAY),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.shouldSendProvisionRequest(200UL));
    TEST_ASSERT_TRUE(mgr.shouldSendProvisionRequest(250UL));

    char req_json[256]{};
    TEST_ASSERT_TRUE(mgr.buildProvisionRequestJson(req_json, sizeof(req_json)));
    TEST_ASSERT_EQUAL_STRING(
        "{\"deviceName\":\"nhom9-smarthome-node-a\","
        "\"provisionDeviceKey\":\"prov_key_123456\","
        "\"provisionDeviceSecret\":\"prov_secret_abcdef\"}",
        req_json);

    mgr.onProvisionRequestSent(250UL);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::PROVISION_WAIT_RESPONSE),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.isProvisionTimedOut(5000UL));

    const char* resp =
        "{\"credentialsType\":\"ACCESS_TOKEN\",\"credentialsValue\":\"tb_tok_987654\","
        "\"status\":\"SUCCESS\",\"extra\":{\"nested\":123}}";
    TEST_ASSERT_TRUE(mgr.handleProvisionResponse(
        reinterpret_cast<const uint8_t*>(resp), std::strlen(resp), 600UL, store));

    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(CredentialSource::PROVISIONED_RUNTIME),
                            static_cast<uint8_t>(mgr.credentialSource()));
    TEST_ASSERT_EQUAL_STRING("tb_tok_987654", mgr.accessToken());
    TEST_ASSERT_EQUAL_UINT32(1UL, store.save_calls);
    TEST_ASSERT_EQUAL_STRING("nhom9-smarthome-node-a", store.device_name.c_str());
    TEST_ASSERT_EQUAL_STRING("tb_tok_987654", store.access_token.c_str());

    // Simulate reboot: new ProvisioningManager loads straight from NVS without provisioning.
    ProvisioningManager reboot_mgr;
    reboot_mgr.begin(cfg, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(reboot_mgr.phase()));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(CredentialSource::NVS_PROVISIONED),
                            static_cast<uint8_t>(reboot_mgr.credentialSource()));
    TEST_ASSERT_EQUAL_STRING("tb_tok_987654", reboot_mgr.accessToken());
    TEST_ASSERT_FALSE(reboot_mgr.canAttemptProvision(1000UL));
}

void test_network_outage_never_wipes_operational_token() {
    InMemoryCredentialStore store;
    store.device_name = "nhom9-smarthome-node-a";
    store.access_token = "persisted_token_abc";

    ProvisioningManager mgr;
    mgr.begin(makeValidProvisionConfig(), store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));

    mgr.onNetworkDisconnected(5000UL);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_STRING("persisted_token_abc", mgr.accessToken());
    TEST_ASSERT_EQUAL_UINT32(0UL, store.clear_calls);
}

void test_device_name_change_invalidates_stale_nvs_and_reprovisions() {
    InMemoryCredentialStore store;
    store.device_name = "old-device-name";
    store.access_token = "old_token_111";

    ProvisioningManager mgr;
    mgr.begin(makeValidProvisionConfig(), store);

    TEST_ASSERT_EQUAL_UINT32(1UL, store.clear_calls);
    TEST_ASSERT_TRUE(mgr.status().device_name_mismatch_cleared);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::NEED_PROVISION),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.hasAccessToken());
}

void test_failure_timeout_and_malformed_responses_enter_capped_backoff() {
    InMemoryCredentialStore store;
    ProvisioningManager mgr;
    mgr.begin(makeValidProvisionConfig(), store);

    // Attempt 1: FAILURE from ThingsBoard Cloud (e.g., pre-provisioned device not found)
    mgr.onProvisionConnected(1000UL);
    mgr.onProvisionRequestSent(1200UL);
    const char* fail_resp = "{\"status\":\"FAILURE\",\"errorMsg\":\"Provision request is not found!\"}";
    TEST_ASSERT_FALSE(mgr.handleProvisionResponse(
        reinterpret_cast<const uint8_t*>(fail_resp), std::strlen(fail_resp), 1300UL, store));

    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::PROVISION_BACKOFF),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_UINT32(2000UL, mgr.status().current_backoff_ms);
    TEST_ASSERT_EQUAL_STRING("Provision request is not found!", mgr.status().last_error);
    TEST_ASSERT_FALSE(mgr.canAttemptProvision(3299UL));
    TEST_ASSERT_TRUE(mgr.canAttemptProvision(3300UL));

    // Attempt 2: Timeout
    mgr.onProvisionConnected(3300UL);
    mgr.onProvisionRequestSent(3500UL);
    TEST_ASSERT_FALSE(mgr.isProvisionTimedOut(13499UL));
    TEST_ASSERT_TRUE(mgr.isProvisionTimedOut(13500UL));
    mgr.onProvisionFailure(13500UL, "provision_response_timeout");
    TEST_ASSERT_EQUAL_UINT32(4000UL, mgr.status().current_backoff_ms);

    // Attempt 3: Unsupported credentialsType (e.g., MQTT_BASIC when expecting ACCESS_TOKEN)
    mgr.onProvisionConnected(17500UL);
    mgr.onProvisionRequestSent(17700UL);
    const char* wrong_type =
        "{\"status\":\"SUCCESS\",\"credentialsType\":\"MQTT_BASIC\",\"credentialsValue\":\"{}\"}";
    TEST_ASSERT_FALSE(mgr.handleProvisionResponse(
        reinterpret_cast<const uint8_t*>(wrong_type), std::strlen(wrong_type), 17800UL, store));
    TEST_ASSERT_EQUAL_UINT32(8000UL, mgr.status().current_backoff_ms);

    // Attempt 4: Malformed JSON
    mgr.onProvisionConnected(25800UL);
    mgr.onProvisionRequestSent(26000UL);
    const char* bad_json = "{not valid json";
    TEST_ASSERT_FALSE(mgr.handleProvisionResponse(
        reinterpret_cast<const uint8_t*>(bad_json), std::strlen(bad_json), 26100UL, store));
    TEST_ASSERT_EQUAL_UINT32(16000UL, mgr.status().current_backoff_ms);

    // Attempt 5: Backoff remains capped at 16000ms
    mgr.onProvisionConnected(42100UL);
    mgr.onProvisionFailure(42200UL, "drop");
    TEST_ASSERT_EQUAL_UINT32(16000UL, mgr.status().current_backoff_ms);
    TEST_ASSERT_EQUAL_UINT32(0UL, store.save_calls);
}

void test_placeholders_unconfigured_and_static_fallback_behavior() {
    InMemoryCredentialStore store;
    ProvisioningManager mgr;

    ProvisioningConfig placeholders;
    placeholders.device_name = "YOUR_DEVICE_NAME";
    placeholders.provision_key = "PUT_PROVISION_KEY_HERE";
    placeholders.provision_secret = "YOUR_PROVISION_SECRET";
    placeholders.fallback_access_token = "NODE_A_ACCESS_TOKEN";
    mgr.begin(placeholders, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::UNCONFIGURED),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.isProvisionConfigValid());
    TEST_ASSERT_FALSE(mgr.canAttemptProvision(0UL));

    // When provisioning is unconfigured but static token IS configured, use STATIC_FALLBACK.
    ProvisioningConfig static_only;
    static_only.device_name = "nhom9-smarthome-node-a";
    static_only.provision_key = "YOUR_PROVISION_KEY";
    static_only.provision_secret = "";
    static_only.fallback_access_token = "real_static_token_xyz";
    mgr.begin(static_only, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(CredentialSource::STATIC_FALLBACK),
                            static_cast<uint8_t>(mgr.credentialSource()));
    TEST_ASSERT_EQUAL_STRING("real_static_token_xyz", mgr.accessToken());
}

void test_reset_credentials_and_nvs_save_failure_resilience() {
    InMemoryCredentialStore store;
    store.fail_save = true;
    ProvisioningManager mgr;
    mgr.begin(makeValidProvisionConfig(), store);

    mgr.onProvisionConnected(10UL);
    mgr.onProvisionRequestSent(200UL);
    const char* resp =
        "{\"status\":\"SUCCESS\",\"credentialsType\":\"ACCESS_TOKEN\",\"credentialsValue\":\"ram_tok_1\"}";
    TEST_ASSERT_TRUE(mgr.handleProvisionResponse(
        reinterpret_cast<const uint8_t*>(resp), std::strlen(resp), 300UL, store));

    TEST_ASSERT_TRUE(mgr.status().nvs_save_failed);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_STRING("ram_tok_1", mgr.accessToken());

    // Explicit reset clears store and returns to NEED_PROVISION.
    store.fail_save = false;
    mgr.resetCredentials(store);
    TEST_ASSERT_EQUAL_UINT32(1UL, store.clear_calls);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::NEED_PROVISION),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.hasAccessToken());
}

void test_millis_rollover_in_sub_delay_timeout_and_backoff() {
    InMemoryCredentialStore store;
    ProvisioningManager mgr;
    mgr.begin(makeValidProvisionConfig(), store);

    const uint32_t near_wrap = 0xFFFFFF80UL;  // 128ms before 32-bit wrap
    mgr.onProvisionConnected(near_wrap);
    TEST_ASSERT_FALSE(mgr.shouldSendProvisionRequest(0xFFFFFFFEUL));  // +126ms
    TEST_ASSERT_TRUE(mgr.shouldSendProvisionRequest(22UL));           // +150ms across wrap

    mgr.onProvisionRequestSent(near_wrap);
    TEST_ASSERT_FALSE(mgr.isProvisionTimedOut(9871UL));
    TEST_ASSERT_TRUE(mgr.isProvisionTimedOut(9872UL));

    mgr.onProvisionFailure(near_wrap, "timeout_wrap");
    TEST_ASSERT_FALSE(mgr.canAttemptProvision(1871UL));
    TEST_ASSERT_TRUE(mgr.canAttemptProvision(1872UL));
}

void test_x509_mode_skips_mqtt_provision_and_applies_external_token() {
    InMemoryCredentialStore store;
    ProvisioningManager mgr;
    ProvisioningConfig cfg = makeValidProvisionConfig();
    cfg.enable_mqtt_provisioning = false;
    cfg.fallback_access_token = nullptr;

    mgr.begin(cfg, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::UNCONFIGURED),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_FALSE(mgr.hasAccessToken());

    TEST_ASSERT_FALSE(mgr.applyExternalToken("node-a", "NODE_A_ACCESS_TOKEN", store));
    TEST_ASSERT_TRUE(mgr.applyExternalToken("node-a", "real_tb_token_abc123", store));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(mgr.phase()));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(CredentialSource::PROVISIONED_RUNTIME),
                            static_cast<uint8_t>(mgr.credentialSource()));
    TEST_ASSERT_EQUAL_STRING("real_tb_token_abc123", store.access_token.c_str());

    ProvisioningManager reboot_mgr;
    reboot_mgr.begin(cfg, store);
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(AuthPhase::READY_OPERATIONAL),
                            static_cast<uint8_t>(reboot_mgr.phase()));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(CredentialSource::NVS_PROVISIONED),
                            static_cast<uint8_t>(reboot_mgr.credentialSource()));
}

void test_parse_runtime_config_json_supports_full_and_partial_payloads() {
    tb_auth::RuntimeNetworkConfig cfg{};
    const char* full_json =
        "{\"device_name\":\"node-a\",\"wifi_ssid\":\"MyHome\",\"wifi_password\":\"secret123\","
        "\"mqtt_host\":\"192.168.1.50\",\"mqtt_port\":1883,\"access_token\":\"tok_123456\"}";
    TEST_ASSERT_TRUE(tb_auth::parseRuntimeConfigJson(full_json, std::strlen(full_json), &cfg));
    TEST_ASSERT_EQUAL_STRING("node-a", cfg.device_name);
    TEST_ASSERT_EQUAL_STRING("MyHome", cfg.wifi_ssid);
    TEST_ASSERT_EQUAL_STRING("secret123", cfg.wifi_password);
    TEST_ASSERT_EQUAL_STRING("192.168.1.50", cfg.mqtt_host);
    TEST_ASSERT_EQUAL_UINT16(1883U, cfg.mqtt_port);
    TEST_ASSERT_EQUAL_STRING("tok_123456", cfg.access_token);

    const char* partial_open_wifi =
        "{\"wifi_ssid\":\"OpenNet\",\"wifi_password\":\"\",\"mqtt_port\":\"8883\","
        "\"access_token\":\"tok_open\"}";
    TEST_ASSERT_TRUE(
        tb_auth::parseRuntimeConfigJson(partial_open_wifi, std::strlen(partial_open_wifi), &cfg));
    TEST_ASSERT_EQUAL_STRING("OpenNet", cfg.wifi_ssid);
    TEST_ASSERT_EQUAL_STRING("", cfg.wifi_password);
    TEST_ASSERT_EQUAL_UINT16(8883U, cfg.mqtt_port);
    TEST_ASSERT_FALSE(cfg.hasMqttHost());

    const char* bad_port = "{\"access_token\":\"tok_ok\",\"mqtt_port\":70000}";
    TEST_ASSERT_FALSE(tb_auth::parseRuntimeConfigJson(bad_port, std::strlen(bad_port), &cfg));

    const char* empty_ssid = "{\"access_token\":\"tok_ok\",\"wifi_ssid\":\"\"}";
    TEST_ASSERT_FALSE(tb_auth::parseRuntimeConfigJson(empty_ssid, std::strlen(empty_ssid), &cfg));
}

void test_factory_reset_detector_debounce_hold_and_rollover() {
    tb_auth::FactoryResetDetector detector(3000UL, 50UL);

    // Bounce shorter than 50ms must not start hold
    TEST_ASSERT_FALSE(detector.update(100UL, true));
    TEST_ASSERT_FALSE(detector.update(130UL, false));
    TEST_ASSERT_FALSE(detector.isDebouncedPressed());

    // Valid press near 32-bit wrap: stable at 0xFFFFFF00 + 50ms = 0xFFFFFF32
    TEST_ASSERT_FALSE(detector.update(0xFFFFFF00UL, true));
    TEST_ASSERT_FALSE(detector.update(0xFFFFFF32UL, true));
    TEST_ASSERT_TRUE(detector.isDebouncedPressed());

    // 2999ms after stable press (0xFFFFFF32 + 2999 = 2793) -> not yet
    TEST_ASSERT_FALSE(detector.update(2793UL, true));
    // 3000ms after stable press (0xFFFFFF32 + 3000 = 2794) -> triggers once
    TEST_ASSERT_TRUE(detector.update(2794UL, true));
    // Staying held must not re-trigger
    TEST_ASSERT_FALSE(detector.update(3500UL, true));

    // Release resets state for next hold
    TEST_ASSERT_FALSE(detector.update(3600UL, false));
    TEST_ASSERT_FALSE(detector.update(3660UL, false));
    TEST_ASSERT_FALSE(detector.isDebouncedPressed());
}

}  // namespace

void setUp(void) {}
void tearDown(void) {}

int main(int, char**) {
    UNITY_BEGIN();
    RUN_TEST(test_first_boot_provision_success_persists_token_and_reboots_directly);
    RUN_TEST(test_network_outage_never_wipes_operational_token);
    RUN_TEST(test_device_name_change_invalidates_stale_nvs_and_reprovisions);
    RUN_TEST(test_failure_timeout_and_malformed_responses_enter_capped_backoff);
    RUN_TEST(test_placeholders_unconfigured_and_static_fallback_behavior);
    RUN_TEST(test_reset_credentials_and_nvs_save_failure_resilience);
    RUN_TEST(test_millis_rollover_in_sub_delay_timeout_and_backoff);
    RUN_TEST(test_x509_mode_skips_mqtt_provision_and_applies_external_token);
    RUN_TEST(test_parse_runtime_config_json_supports_full_and_partial_payloads);
    RUN_TEST(test_factory_reset_detector_debounce_hold_and_rollover);
    return UNITY_END();
}
