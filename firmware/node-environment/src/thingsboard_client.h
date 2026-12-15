#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <stdint.h>

#include "node_automation.h"
#include "nvs_credential_store.h"
#include "nvs_threshold_store.h"
#include "tb_provisioning.h"
#include "thingsboard_config.h"
#include "x509_attestation_signer.h"

#if TB_EFFECTIVE_USE_TLS
#include <WiFiClientSecure.h>
#else
#include <WiFiClient.h>
#endif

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
    uint32_t rpc_received_count = 0;
    uint32_t rpc_applied_count = 0;
};

class ThingsBoardClient {
public:
    ThingsBoardClient();

    void begin();
    bool loadPersistedThresholds(AutomationController& automation);
    void tick(uint32_t now_ms,
              bool wifi_connected,
              AutomationController& automation,
              const TelemetrySnapshot& telemetry,
              bool state_changed);

    bool isConnected();
    const ThingsBoardStats& stats() const { return stats_; }
    tb_auth::AuthPhase authPhase() const { return provision_mgr_.phase(); }
    const tb_auth::ProvisioningStatus& authStatus() const { return provision_mgr_.status(); }
    void resetProvisionedCredentials();

private:
#if TB_EFFECTIVE_USE_TLS
    WiFiClientSecure wifi_client_;
#else
    WiFiClient wifi_client_;
#endif
    PubSubClient mqtt_client_;
    AutomationController* automation_ptr_ = nullptr;
    tb_auth::NvsCredentialStore nvs_store_;
    NvsThresholdStore threshold_store_;
    tb_auth::ProvisioningManager provision_mgr_;
    pki_attestation::X509AttestationSigner pki_signer_;

    char client_id_[36]{};
    char serial_cmd_buf_[160]{};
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

    static ThingsBoardClient* instance_;

    static void onMqttMessageStatic(char* topic, uint8_t* payload, unsigned int length);
    void onMqttMessage(char* topic, uint8_t* payload, unsigned int length);

    void pollSerialAuthCommands();
    bool isUtcTimeSynced() const;
    void logTlsErrorIfAvailable();
    void handleProvisioningTick(uint32_t now_ms);
    bool reconnect(uint32_t now_ms);
    void sendClientAttributes();
    void requestSharedThresholds();
    void publishThresholdAttributes(const char* sync_status);
    void sendTelemetry(uint32_t now_ms,
                       const AutomationState& auto_state,
                       const TelemetrySnapshot& telemetry);
    void handleAttributesMessage(const uint8_t* payload, unsigned int length);
    void handleRpcRequest(const char* request_id,
                          const uint8_t* payload,
                          unsigned int length);
};

}  // namespace node_env
