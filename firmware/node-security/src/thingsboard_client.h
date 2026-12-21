#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <WiFiClient.h>
#include <WiFiClientSecure.h>
#include <stdint.h>

#include "command_guard.h"
#include "node_security.h"
#include "nvs_credential_store.h"
#include "offline_security_event_queue.h"
#include "ota_core.h"
#include "ota_esp32.h"
#include "tb_provisioning.h"
#include "thingsboard_config.h"
#include "utc_time.h"
#include "x509_attestation_signer.h"

namespace node_sec_arduino {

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
    using SafeSyncCallback = void (*)(void*);
    void setSafeSyncCallback(SafeSyncCallback cb, void* ctx) {
        safe_sync_cb_ = cb;
        safe_sync_ctx_ = ctx;
    }
    void tick(uint32_t now_ms,
              bool wifi_connected,
              node_sec::SecurityController& security,
              bool state_changed,
              const char* event_type = nullptr,
              const char* trigger_source = nullptr);

    bool isConnected();
    const ThingsBoardStats& stats() const { return stats_; }
    size_t offlineQueueSize() const { return offline_queue_.size(); }
    uint64_t offlineQueueEvicted() const { return offline_queue_.evicted_count(); }
    uint64_t offlineQueueRejected() const { return offline_queue_.rejected_count(); }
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
    node_sec::SecurityController* security_ptr_ = nullptr;
    tb_auth::NvsCredentialStore nvs_store_;
    tb_auth::ProvisioningManager provision_mgr_;
    pki_attestation::X509AttestationSigner pki_signer_;
    node_sec::CommandGuard command_guard_;
    node_sec::BoundedSecurityEventQueue<node_sec::QueuedSecurityEvent, 20U> offline_queue_;
    node_sec::BackfillPacer backfill_pacer_;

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

    bool force_telemetry_ = false;
    bool rpc_state_dirty_ = false;
    const char* rpc_event_type_ = nullptr;
    const char* rpc_trigger_source_ = nullptr;
    uint32_t last_reconnect_attempt_ms_ = 0;
    uint32_t last_telemetry_ms_ = 0;
    ThingsBoardStats stats_{};

    ota_esp32::EspBootGuard* boot_guard_ptr_ = nullptr;
    SafeSyncCallback safe_sync_cb_ = nullptr;
    void* safe_sync_ctx_ = nullptr;
    ota_core::OtaSessionTracker ota_tracker_;
    bool pending_ota_exec_ = false;
    ota_core::OtaMetadata pending_ota_meta_{};
    bool has_deferred_ota_ = false;
    ota_core::OtaMetadata deferred_ota_meta_{};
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
    bool reconnect(uint32_t now_ms, const node_sec::SecurityState& state);
    void sendClientAttributes(const node_sec::SecurityState& state);
    void requestSharedAttributes();
    void publishOtaStatus(ota_core::OtaState state, const char* fw_error = nullptr);
    void evaluateOtaMetadata(const ota_core::OtaMetadata& ota_meta);
    void executePendingOta();
    void handleAttributesMessage(const uint8_t* payload, unsigned int length);
    bool sendTelemetry(uint32_t now_ms,
                       const node_sec::SecurityState& state,
                       const char* event_type,
                       const char* trigger_source);
    void enqueueOfflineEvent(uint32_t now_ms,
                             const node_sec::SecurityState& state,
                             const char* event_type,
                             const char* trigger_source);
    void drainOneOfflineEvent(uint32_t now_ms);
    void handleRpcRequest(const char* request_id,
                          const uint8_t* payload,
                          unsigned int length);
};

}  // namespace node_sec_arduino
