#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <WiFiClient.h>
#include <stdint.h>

#include "node_security.h"
#include "thingsboard_config.h"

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

private:
    WiFiClient wifi_client_;
    PubSubClient mqtt_client_;
    node_sec::SecurityController* security_ptr_ = nullptr;

    bool was_connected_ = false;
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
