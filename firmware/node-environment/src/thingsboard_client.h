#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <WiFiClient.h>
#include <WiFiClientSecure.h>
#include <stdint.h>

#include "command_guard.h"
#include "node_automation.h"
#include "nvs_credential_store.h"
#include "nvs_threshold_store.h"
#include "offline_fifo_queue.h"
#include "ota_core.h"
#include "ota_esp32.h"
#include "tb_provisioning.h"
#include "thingsboard_config.h"
#include "utc_time.h"
#include "x509_attestation_signer.h"

namespace node_env {

struct TelemetrySnapshot {
    float temperature_c = 0.0f;
    float humidity_pct = 0.0f;
    bool temp_hum_valid = false;
    float light_lux = 0.0f;
    bool light_valid = false;
};

struct ThingsBoardStats {
    uint32_t connect_count = 0;
    uint32_t disconnect_count = 0;
    uint32_t telemetry_sent_count = 0;
    uint32_t backfill_sent_count = 0;
    uint32_t offline_enqueued_count = 0;
    uint32_t rpc_received_count = 0;
    uint32_t rpc_applied_count = 0;
};

class ThingsBoardClient {
public:
    ThingsBoardClient();

    void begin();
    void setBootGuard(ota_esp32::EspBootGuard* boot_guard) { boot_guard_ptr_ = boot_guard; }
    using PreRebootCallback = void (*)(void*);
    void setPreRebootCallback(PreRebootCallback cb, void* ctx) {
        pre_reboot_cb_ = cb;
        pre_reboot_ctx_ = ctx;
    }
    bool loadPersistedThresholds(AutomationController& automation);
    void tick(uint32_t now_ms,
              bool wifi_connected,
              AutomationController& automation,
              const TelemetrySnapshot& telemetry,
              bool state_changed);

    bool isConnected();
    const ThingsBoardStats& stats() const { return stats_; }
    size_t offlineQueueSize() const { return offline_queue_.size(); }
    uint64_t offlineQueueDropped() const { return offline_queue_.dropped_count(); }
    tb_auth::AuthPhase authPhase() const { return provision_mgr_.phase(); }
    const tb_auth::ProvisioningStatus& authStatus() const { return provision_mgr_.status(); }
    void resetProvisionedCredentials();

    bool applyRuntimeConfigJson(const char* json, size_t json_len);
    bool consumePendingWifiReconfig(tb_auth::RuntimeNetworkConfig* out_cfg);
    bool loadSavedRuntimeConfig(tb_auth::RuntimeNetworkConfig* out_cfg) const {
        return nvs_store_.loadRuntimeConfig(out_cfg);
    }
    const pki_attestation::X509AttestationSigner& pkiSigner() const { return pki_signer_; }
    pki_attestation::X509AttestationSigner& mutablePkiSigner() { return pki_signer_; }

    const char* effectiveMqttHost() const { return effective_mqtt_host_; }
    uint16_t effectiveMqttPort() const { return effective_mqtt_port_; }
    bool effectiveUseTls() const { return effective_use_tls_; }

private:
    WiFiClient plain_wifi_client_;
    WiFiClientSecure tls_wifi_client_;
    PubSubClient mqtt_client_;
    AutomationController* automation_ptr_ = nullptr;
    tb_auth::NvsCredentialStore nvs_store_;
    NvsThresholdStore threshold_store_;
    tb_auth::ProvisioningManager provision_mgr_;
    pki_attestation::X509AttestationSigner pki_signer_;
    CommandGuard command_guard_;
    BoundedFifoQueue<QueuedEnvTelemetry, 24U> offline_queue_;
    BackfillPacer backfill_pacer_;

    char client_id_[36]{};
    char effective_mqtt_host_[tb_auth::RuntimeNetworkConfig::kMaxMqttHostLen + 1]{};
    uint16_t effective_mqtt_port_ = thingsboard_config::kPort;
    bool effective_use_tls_ = thingsboard_config::kUseTls;

    bool pending_wifi_reconfig_ = false;
    tb_auth::RuntimeNetworkConfig pending_runtime_cfg_{};

    char serial_cmd_buf_[512]{};
    size_t serial_cmd_len_ = 0U;
    uint32_t last_tick_ms_ = 0UL;

    bool was_connected_ = false;
    bool sntp_started_ = false;
    bool sntp_wait_logged_ = false;
    bool sntp_timeout_logged_ = false;
    bool sntp_synced_logged_ = false;
    uint32_t sntp_start_ms_ = 0UL;
    uint32_t last_reconnect_attempt_ms_ = 0UL;
    uint32_t last_telemetry_ms_ = 0UL;
    ThingsBoardStats stats_{};

    ota_esp32::EspBootGuard* boot_guard_ptr_ = nullptr;
    PreRebootCallback pre_reboot_cb_ = nullptr;
    void* pre_reboot_ctx_ = nullptr;
    ota_core::OtaSessionTracker ota_tracker_;
    bool pending_ota_exec_ = false;
    bool ota_sntp_wait_logged_ = false;
    ota_core::OtaMetadata pending_ota_meta_{};
    bool pending_ota_fail_report_ = false;
    char last_ota_error_[64]{};

    static ThingsBoardClient* instance_;

    static void onMqttMessageStatic(char* topic, uint8_t* payload, unsigned int length);
    void onMqttMessage(char* topic, uint8_t* payload, unsigned int length);

    void configureMqttTransport(const tb_auth::RuntimeNetworkConfig* runtime_cfg);
    void pollSerialAuthCommands();
    void logCurrentConfig() const;
    bool isUtcTimeSynced() const;
    int64_t currentEpochMs(uint32_t now_ms) const;
    void logTlsErrorIfAvailable();
    bool reconnect(uint32_t now_ms);
    void sendClientAttributes();
    void requestSharedThresholds();
    void publishThresholdAttributes(const char* sync_status);
    void publishOtaStatus(ota_core::OtaState state, const char* fw_error = nullptr);
    void resolveOtaHttpTarget(char* out_host,
                              size_t out_host_size,
                              uint16_t* out_port,
                              bool* out_use_tls) const;
    void executePendingOta();
    bool sendTelemetry(uint32_t now_ms,
                       const AutomationState& auto_state,
                       const TelemetrySnapshot& telemetry);
    void enqueueOfflineTelemetry(uint32_t now_ms,
                                 const AutomationState& auto_state,
                                 const TelemetrySnapshot& telemetry);
    void drainOneOfflineTelemetry(uint32_t now_ms);
    void handleAttributesMessage(const uint8_t* payload, unsigned int length);
    void handleRpcRequest(const char* request_id,
                          const uint8_t* payload,
                          unsigned int length);
};

}  // namespace node_env
