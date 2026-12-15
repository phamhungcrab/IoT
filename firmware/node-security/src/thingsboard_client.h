#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <stdint.h>

#include "node_security.h"
#include "nvs_credential_store.h"
#include "tb_provisioning.h"
#include "thingsboard_config.h"
#include "x509_attestation_signer.h"

#if TB_EFFECTIVE_USE_TLS
#include <WiFiClientSecure.h>
#else
#include <WiFiClient.h>
#endif

namespace node_sec_arduino {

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
    void tick(uint32_t now_ms,
              bool wifi_connected,
              node_sec::SecurityController& security,
              bool state_changed,
              const char* event_type = nullptr,
              const char* trigger_source = nullptr);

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
    node_sec::SecurityController* security_ptr_ = nullptr;
    tb_auth::NvsCredentialStore nvs_store_;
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

    bool force_telemetry_ = false;
    bool rpc_state_dirty_ = false;
    const char* rpc_event_type_ = nullptr;
    const char* rpc_trigger_source_ = nullptr;
    uint32_t last_reconnect_attempt_ms_ = 0;
    uint32_t last_telemetry_ms_ = 0;
    ThingsBoardStats stats_{};

    static ThingsBoardClient* instance_;

    static void onMqttMessageStatic(char* topic, uint8_t* payload, unsigned int length);
    void onMqttMessage(char* topic, uint8_t* payload, unsigned int length);

    void pollSerialAuthCommands();
    bool isUtcTimeSynced() const;
    void logTlsErrorIfAvailable();
    void handleProvisioningTick(uint32_t now_ms);
    bool reconnect(uint32_t now_ms, const node_sec::SecurityState& state);
    void sendClientAttributes(const node_sec::SecurityState& state);
    void sendTelemetry(uint32_t now_ms,
                       const node_sec::SecurityState& state,
                       const char* event_type,
                       const char* trigger_source);
    void handleRpcRequest(const char* request_id,
                          const uint8_t* payload,
                          unsigned int length);
};

}  // namespace node_sec_arduino
