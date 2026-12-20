#pragma once

#include <atomic>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>
#include <mqtt_client.h>
#include <stddef.h>
#include <stdint.h>

#include "tb_mqtt_core.h"

namespace tb_mqtt_esp32 {

struct TbMqttEvent {
    static constexpr size_t kMaxTopicLen = 96U;
    static constexpr size_t kMaxPayloadLen = 1024U;

    enum class Type : uint8_t {
        CONNECTED = 0,
        DISCONNECTED = 1,
        ERROR = 2,
        DATA = 3
    };

    Type type = Type::DISCONNECTED;
    int32_t error_type = 0;
    int32_t err_code = 0;
    int32_t err_extra = 0;
    uint16_t topic_len = 0U;
    uint16_t payload_len = 0U;
    char topic[kMaxTopicLen]{};
    uint8_t payload[kMaxPayloadLen]{};
};

struct TbMqttClientConfig {
    tb_mqtt_core::ResolvedEndpoint endpoint{};
    const char* client_id = nullptr;
    const char* username = nullptr;
    const char* password = nullptr;
    bool use_builtin_ca_bundle = true;
    const char* root_ca_pem = nullptr;
    const char* ws_subprotocol = "binary";
    uint16_t keepalive_sec = 30U;
    uint32_t reconnect_timeout_ms = 5000UL;
    uint32_t network_timeout_ms = 10000UL;
    uint16_t buffer_size = 1024U;
    uint16_t task_stack_size = 6144U;
};

class TbMqttTransport {
public:
    static constexpr UBaseType_t kEventQueueDepth = 8U;

    TbMqttTransport() = default;
    ~TbMqttTransport();

    TbMqttTransport(const TbMqttTransport&) = delete;
    TbMqttTransport& operator=(const TbMqttTransport&) = delete;

    bool start(const TbMqttClientConfig& cfg);
    void stopAndDestroy();

    bool isStarted() const { return client_ != nullptr; }
    bool isConnected() const { return connected_.load(std::memory_order_acquire); }

    bool pollEvent(TbMqttEvent* out_event);

    bool subscribe(const char* topic, int qos = 1);
    bool publish(const char* topic, const char* data, size_t len, int qos = 1, bool retain = false);
    bool publishStr(const char* topic, const char* str, int qos = 1, bool retain = false);

private:
    esp_mqtt_client_handle_t client_ = nullptr;
    QueueHandle_t queue_ = nullptr;
    std::atomic<bool> connected_{false};

    tb_mqtt_core::ResolvedEndpoint endpoint_{};
    char client_id_[48]{};
    char username_[128]{};
    char password_[128]{};
    bool has_ws_subprotocol_ = false;
    char ws_subprotocol_[32]{};

    // Single-producer (esp-mqtt task) chunk reassembly buffer and queue staging struct
    TbMqttEvent tx_event_{};
    char rx_topic_[TbMqttEvent::kMaxTopicLen]{};
    uint16_t rx_topic_len_ = 0U;
    uint8_t rx_payload_[TbMqttEvent::kMaxPayloadLen]{};
    size_t rx_received_len_ = 0U;
    size_t rx_total_len_ = 0U;
    bool rx_overflow_ = false;

    static void onMqttEventStatic(void* handler_args,
                                  esp_event_base_t base,
                                  int32_t event_id,
                                  void* event_data);
    void onMqttEvent(int32_t event_id, esp_mqtt_event_handle_t event);
    void enqueueSimpleEvent(TbMqttEvent::Type type,
                            int32_t error_type = 0,
                            int32_t err_code = 0,
                            int32_t err_extra = 0);
    void resetRxAssembly();
};

}  // namespace tb_mqtt_esp32
