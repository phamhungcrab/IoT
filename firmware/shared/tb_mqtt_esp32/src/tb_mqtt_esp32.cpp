#include "tb_mqtt_esp32.h"

#include <Arduino.h>
#include <esp_crt_bundle.h>
#include <esp_transport_ws.h>
#include <string.h>

namespace tb_mqtt_esp32 {
namespace {

void copyStrBounded(char* dst, size_t dst_size, const char* src) {
    if (dst == nullptr || dst_size == 0U) {
        return;
    }
    if (src == nullptr) {
        dst[0] = '\0';
        return;
    }
    strncpy(dst, src, dst_size - 1U);
    dst[dst_size - 1U] = '\0';
}

esp_mqtt_transport_t toEspTransport(tb_mqtt_core::TransportKind kind) {
    switch (kind) {
        case tb_mqtt_core::TransportKind::MQTT_WSS:
            return MQTT_TRANSPORT_OVER_WSS;
        case tb_mqtt_core::TransportKind::MQTT_WS:
            return MQTT_TRANSPORT_OVER_WS;
        case tb_mqtt_core::TransportKind::MQTTS_TLS:
            return MQTT_TRANSPORT_OVER_SSL;
        case tb_mqtt_core::TransportKind::MQTT_TCP:
        default:
            return MQTT_TRANSPORT_OVER_TCP;
    }
}

}  // namespace

TbMqttTransport::~TbMqttTransport() {
    stopAndDestroy();
}

void TbMqttTransport::resetRxAssembly() {
    rx_topic_[0] = '\0';
    rx_topic_len_ = 0U;
    rx_received_len_ = 0U;
    rx_total_len_ = 0U;
    rx_overflow_ = false;
}

bool TbMqttTransport::start(const TbMqttClientConfig& cfg) {
    stopAndDestroy();

    if (cfg.endpoint.host[0] == '\0' || cfg.endpoint.port == 0U) {
        return false;
    }

    queue_ = xQueueCreate(kEventQueueDepth, sizeof(TbMqttEvent));
    if (queue_ == nullptr) {
        return false;
    }

    endpoint_ = cfg.endpoint;
    copyStrBounded(client_id_, sizeof(client_id_), cfg.client_id);
    copyStrBounded(username_, sizeof(username_), cfg.username);
    copyStrBounded(password_, sizeof(password_), cfg.password);
    has_ws_subprotocol_ = (cfg.ws_subprotocol != nullptr && cfg.ws_subprotocol[0] != '\0');
    copyStrBounded(ws_subprotocol_, sizeof(ws_subprotocol_), cfg.ws_subprotocol);

    esp_mqtt_client_config_t mqtt_cfg{};
    mqtt_cfg.broker.address.hostname = endpoint_.host;
    mqtt_cfg.broker.address.port = endpoint_.port;
    mqtt_cfg.broker.address.transport = toEspTransport(endpoint_.transport);
    if (endpoint_.is_websocket) {
        mqtt_cfg.broker.address.path = endpoint_.path;
    }

    if (endpoint_.use_tls) {
        if (cfg.use_builtin_ca_bundle) {
            mqtt_cfg.broker.verification.crt_bundle_attach = &esp_crt_bundle_attach;
        } else if (cfg.root_ca_pem != nullptr && cfg.root_ca_pem[0] != '\0') {
            mqtt_cfg.broker.verification.certificate = cfg.root_ca_pem;
        } else {
            stopAndDestroy();
            return false;
        }
    }

    if (client_id_[0] != '\0') {
        mqtt_cfg.credentials.client_id = client_id_;
    }
    if (username_[0] != '\0') {
        mqtt_cfg.credentials.username = username_;
    }
    if (password_[0] != '\0') {
        mqtt_cfg.credentials.authentication.password = password_;
    }

    mqtt_cfg.session.keepalive = (cfg.keepalive_sec > 0U) ? cfg.keepalive_sec : 30U;
    mqtt_cfg.network.reconnect_timeout_ms =
        (cfg.reconnect_timeout_ms > 0UL) ? static_cast<int>(cfg.reconnect_timeout_ms) : 5000;
    mqtt_cfg.network.timeout_ms =
        (cfg.network_timeout_ms > 0UL) ? static_cast<int>(cfg.network_timeout_ms) : 10000;
    mqtt_cfg.network.disable_auto_reconnect = false;
    mqtt_cfg.buffer.size = (cfg.buffer_size >= 512U) ? cfg.buffer_size : 1024U;
    mqtt_cfg.buffer.out_size = mqtt_cfg.buffer.size;
    mqtt_cfg.task.stack_size = (cfg.task_stack_size >= 4096U) ? cfg.task_stack_size : 6144U;

    client_ = esp_mqtt_client_init(&mqtt_cfg);
    if (client_ == nullptr) {
        stopAndDestroy();
        return false;
    }

    if (esp_mqtt_client_register_event(
            client_, MQTT_EVENT_ANY, TbMqttTransport::onMqttEventStatic, this) != ESP_OK) {
        stopAndDestroy();
        return false;
    }

    if (esp_mqtt_client_start(client_) != ESP_OK) {
        stopAndDestroy();
        return false;
    }

    return true;
}

void TbMqttTransport::stopAndDestroy() {
    connected_.store(false, std::memory_order_release);
    if (client_ != nullptr) {
        esp_mqtt_client_stop(client_);
        esp_mqtt_client_destroy(client_);
        client_ = nullptr;
    }
    if (queue_ != nullptr) {
        vQueueDelete(queue_);
        queue_ = nullptr;
    }
    resetRxAssembly();
}

bool TbMqttTransport::pollEvent(TbMqttEvent* out_event) {
    if (queue_ == nullptr || out_event == nullptr) {
        return false;
    }
    return xQueueReceive(queue_, out_event, 0) == pdTRUE;
}

bool TbMqttTransport::subscribe(const char* topic, int qos) {
    if (client_ == nullptr || !isConnected() || topic == nullptr || topic[0] == '\0') {
        return false;
    }
    return esp_mqtt_client_subscribe_single(client_, topic, qos) >= 0;
}

bool TbMqttTransport::publish(const char* topic,
                              const char* data,
                              size_t len,
                              int qos,
                              bool retain) {
    if (client_ == nullptr || !isConnected() || topic == nullptr || topic[0] == '\0') {
        return false;
    }
    const char* payload_ptr = (data != nullptr) ? data : "";
    const int msg_id = esp_mqtt_client_publish(
        client_, topic, payload_ptr, static_cast<int>(len), qos, retain ? 1 : 0);
    return msg_id >= 0;
}

bool TbMqttTransport::publishStr(const char* topic, const char* str, int qos, bool retain) {
    const size_t len = (str != nullptr) ? strlen(str) : 0U;
    return publish(topic, str, len, qos, retain);
}

void TbMqttTransport::enqueueSimpleEvent(TbMqttEvent::Type type,
                                         int32_t error_type,
                                         int32_t err_code,
                                         int32_t err_extra) {
    if (queue_ == nullptr) {
        return;
    }
    tx_event_.type = type;
    tx_event_.error_type = error_type;
    tx_event_.err_code = err_code;
    tx_event_.err_extra = err_extra;
    tx_event_.topic_len = 0U;
    tx_event_.payload_len = 0U;
    tx_event_.topic[0] = '\0';
    xQueueSend(queue_, &tx_event_, 0);
}

void TbMqttTransport::onMqttEventStatic(void* handler_args,
                                        esp_event_base_t /*base*/,
                                        int32_t event_id,
                                        void* event_data) {
    auto* self = static_cast<TbMqttTransport*>(handler_args);
    if (self != nullptr && event_data != nullptr) {
        self->onMqttEvent(event_id, static_cast<esp_mqtt_event_handle_t>(event_data));
    }
}

void TbMqttTransport::onMqttEvent(int32_t event_id, esp_mqtt_event_handle_t event) {
    switch (static_cast<esp_mqtt_event_id_t>(event_id)) {
        case MQTT_EVENT_BEFORE_CONNECT: {
            if (endpoint_.is_websocket) {
                char* scheme = const_cast<char*>(
                    endpoint_.use_tls ? MQTT_OVER_WSS_SCHEME : MQTT_OVER_WS_SCHEME);
                esp_transport_handle_t ws = esp_mqtt_client_get_transport(event->client, scheme);
                if (ws != nullptr) {
                    esp_transport_ws_set_subprotocol(
                        ws, has_ws_subprotocol_ ? ws_subprotocol_ : nullptr);
                }
            }
            break;
        }
        case MQTT_EVENT_CONNECTED:
            connected_.store(true, std::memory_order_release);
            resetRxAssembly();
            enqueueSimpleEvent(TbMqttEvent::Type::CONNECTED);
            break;

        case MQTT_EVENT_DISCONNECTED:
            connected_.store(false, std::memory_order_release);
            resetRxAssembly();
            enqueueSimpleEvent(TbMqttEvent::Type::DISCONNECTED);
            break;

        case MQTT_EVENT_ERROR: {
            if (event->error_handle != nullptr) {
                const esp_mqtt_error_codes_t* err = event->error_handle;
                int32_t primary = 0;
                int32_t extra = 0;
                if (err->error_type == MQTT_ERROR_TYPE_CONNECTION_REFUSED) {
                    primary = static_cast<int32_t>(err->connect_return_code);
                } else if (err->error_type == MQTT_ERROR_TYPE_TCP_TRANSPORT) {
                    primary = static_cast<int32_t>(err->esp_tls_last_esp_err);
                    extra = (err->esp_tls_cert_verify_flags != 0)
                                ? static_cast<int32_t>(err->esp_tls_cert_verify_flags)
                                : static_cast<int32_t>(err->esp_transport_sock_errno);
                }
                enqueueSimpleEvent(TbMqttEvent::Type::ERROR,
                                   static_cast<int32_t>(err->error_type),
                                   primary,
                                   extra);
            }
            break;
        }

        case MQTT_EVENT_DATA: {
            if (event->current_data_offset == 0) {
                resetRxAssembly();
                rx_total_len_ = (event->total_data_len > 0)
                                    ? static_cast<size_t>(event->total_data_len)
                                    : 0U;
                if (event->topic != nullptr && event->topic_len > 0 &&
                    static_cast<size_t>(event->topic_len) < TbMqttEvent::kMaxTopicLen) {
                    rx_topic_len_ = static_cast<uint16_t>(event->topic_len);
                    memcpy(rx_topic_, event->topic, rx_topic_len_);
                    rx_topic_[rx_topic_len_] = '\0';
                } else {
                    rx_overflow_ = true;
                }
                if (rx_total_len_ == 0U || rx_total_len_ > TbMqttEvent::kMaxPayloadLen) {
                    rx_overflow_ = true;
                }
            }

            const size_t offset = (event->current_data_offset >= 0)
                                      ? static_cast<size_t>(event->current_data_offset)
                                      : 0U;
            const size_t chunk_len = (event->data_len > 0)
                                         ? static_cast<size_t>(event->data_len)
                                         : 0U;

            if (!rx_overflow_ && event->data != nullptr && chunk_len > 0U) {
                if (offset + chunk_len <= TbMqttEvent::kMaxPayloadLen) {
                    memcpy(rx_payload_ + offset, event->data, chunk_len);
                    rx_received_len_ = offset + chunk_len;
                } else {
                    rx_overflow_ = true;
                }
            }

            if (offset + chunk_len >= rx_total_len_) {
                if (!rx_overflow_ && rx_topic_len_ > 0U && rx_received_len_ > 0U &&
                    queue_ != nullptr) {
                    tx_event_.type = TbMqttEvent::Type::DATA;
                    tx_event_.error_type = 0;
                    tx_event_.err_code = 0;
                    tx_event_.err_extra = 0;
                    tx_event_.topic_len = rx_topic_len_;
                    tx_event_.payload_len = static_cast<uint16_t>(rx_received_len_);
                    memcpy(tx_event_.topic, rx_topic_, rx_topic_len_ + 1U);
                    memcpy(tx_event_.payload, rx_payload_, rx_received_len_);
                    xQueueSend(queue_, &tx_event_, 0);
                }
                resetRxAssembly();
            }
            break;
        }

        default:
            break;
    }
}

}  // namespace tb_mqtt_esp32
