#pragma once

#include <Arduino.h>
#include <PubSubClient.h>
#include <WiFiClient.h>
#include <stdint.h>

#include "node_automation.h"
#include "thingsboard_config.h"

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
    void tick(uint32_t now_ms,
              bool wifi_connected,
              AutomationController& automation,
              const TelemetrySnapshot& telemetry,
              bool state_changed);

    bool isConnected();
    const ThingsBoardStats& stats() const { return stats_; }

private:
    WiFiClient wifi_client_;
    PubSubClient mqtt_client_;
    AutomationController* automation_ptr_ = nullptr;

    bool was_connected_ = false;
    uint32_t last_reconnect_attempt_ms_ = 0;
    uint32_t last_telemetry_ms_ = 0;
    ThingsBoardStats stats_{};

    static ThingsBoardClient* instance_;

    static void onMqttMessageStatic(char* topic, uint8_t* payload, unsigned int length);
    void onMqttMessage(char* topic, uint8_t* payload, unsigned int length);

    bool reconnect(uint32_t now_ms);
    void sendClientAttributes();
    void sendTelemetry(uint32_t now_ms,
                       const AutomationState& auto_state,
                       const TelemetrySnapshot& telemetry);
    void handleRpcRequest(const char* request_id,
                          const uint8_t* payload,
                          unsigned int length);
};

}  // namespace node_env
