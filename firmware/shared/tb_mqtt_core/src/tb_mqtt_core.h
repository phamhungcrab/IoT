#pragma once

#include <stddef.h>
#include <stdint.h>

namespace tb_mqtt_core {

enum class TransportKind : uint8_t {
    MQTT_TCP = 0,
    MQTTS_TLS = 1,
    MQTT_WS = 2,
    MQTT_WSS = 3
};

struct EndpointDefaults {
    const char* default_host = "";
    uint16_t default_port = 1883U;
    bool default_use_tls = false;
    bool default_use_ws = false;
    const char* default_ws_path = "/";
};

struct ResolvedEndpoint {
    static constexpr size_t kMaxHostLen = 128U;
    static constexpr size_t kMaxPathLen = 64U;
    static constexpr size_t kMaxUriLen = 224U;

    TransportKind transport = TransportKind::MQTT_TCP;
    char host[kMaxHostLen + 1]{};
    uint16_t port = 1883U;
    char path[kMaxPathLen + 1]{};
    bool use_tls = false;
    bool is_websocket = false;
    char uri[kMaxUriLen + 1]{};
};

const char* transportKindToString(TransportKind kind);

// Resolves runtime host/port (bare host or full mqtt/mqtts/ws/wss URI) with node defaults.
bool resolveMqttEndpoint(const char* raw_host,
                         uint16_t raw_port,
                         const EndpointDefaults& defaults,
                         ResolvedEndpoint* out);

}  // namespace tb_mqtt_core
