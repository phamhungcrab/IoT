#include "tb_mqtt_core.h"

#include <stdio.h>
#include <string.h>

namespace tb_mqtt_core {
namespace {

char toLowerAscii(char c) {
    if (c >= 'A' && c <= 'Z') {
        return static_cast<char>(c + ('a' - 'A'));
    }
    return c;
}

bool startsWithIgnoreCase(const char* str, const char* prefix) {
    if (str == nullptr || prefix == nullptr) {
        return false;
    }
    while (*prefix != '\0') {
        if (*str == '\0' || toLowerAscii(*str) != toLowerAscii(*prefix)) {
            return false;
        }
        ++str;
        ++prefix;
    }
    return true;
}

void copyBounded(char* dst, size_t dst_size, const char* src, size_t src_len) {
    if (dst == nullptr || dst_size == 0U) {
        return;
    }
    if (src == nullptr || src_len == 0U) {
        dst[0] = '\0';
        return;
    }
    const size_t n = (src_len < (dst_size - 1U)) ? src_len : (dst_size - 1U);
    memcpy(dst, src, n);
    dst[n] = '\0';
}

void normalizePath(const char* raw_path, size_t raw_len, char* out_path, size_t out_size) {
    if (out_path == nullptr || out_size < 2U) {
        return;
    }
    if (raw_path == nullptr || raw_len == 0U) {
        out_path[0] = '/';
        out_path[1] = '\0';
        return;
    }
    if (raw_path[0] == '/') {
        copyBounded(out_path, out_size, raw_path, raw_len);
        return;
    }
    out_path[0] = '/';
    copyBounded(out_path + 1U, out_size - 1U, raw_path, raw_len);
}

bool parsePortRange(const char* str, size_t len, uint16_t* out_port) {
    if (str == nullptr || len == 0U || out_port == nullptr) {
        return false;
    }
    uint32_t acc = 0UL;
    for (size_t i = 0U; i < len; ++i) {
        if (str[i] < '0' || str[i] > '9') {
            return false;
        }
        acc = (acc * 10UL) + static_cast<uint32_t>(str[i] - '0');
        if (acc > 65535UL) {
            return false;
        }
    }
    if (acc == 0UL) {
        return false;
    }
    *out_port = static_cast<uint16_t>(acc);
    return true;
}

uint16_t defaultPortForKind(TransportKind kind) {
    switch (kind) {
        case TransportKind::MQTT_WSS:
            return 443U;
        case TransportKind::MQTT_WS:
            return 80U;
        case TransportKind::MQTTS_TLS:
            return 8883U;
        case TransportKind::MQTT_TCP:
        default:
            return 1883U;
    }
}

TransportKind inferTransport(uint16_t port, bool default_use_tls, bool default_use_ws) {
    if (port == 1883U) {
        return TransportKind::MQTT_TCP;
    }
    if (port == 8883U) {
        return TransportKind::MQTTS_TLS;
    }
    if (port == 443U) {
        return TransportKind::MQTT_WSS;
    }
    if (port == 80U) {
        return TransportKind::MQTT_WS;
    }
    if (default_use_ws) {
        return default_use_tls ? TransportKind::MQTT_WSS : TransportKind::MQTT_WS;
    }
    return default_use_tls ? TransportKind::MQTTS_TLS : TransportKind::MQTT_TCP;
}

void buildUriString(ResolvedEndpoint* out) {
    const char* scheme = transportKindToString(out->transport);
    const uint16_t std_port = defaultPortForKind(out->transport);
    if (out->is_websocket) {
        if (out->port == std_port) {
            snprintf(out->uri, sizeof(out->uri), "%s://%s%s", scheme, out->host, out->path);
        } else {
            snprintf(out->uri, sizeof(out->uri), "%s://%s:%u%s", scheme, out->host,
                     static_cast<unsigned>(out->port), out->path);
        }
    } else {
        snprintf(out->uri, sizeof(out->uri), "%s://%s:%u", scheme, out->host,
                 static_cast<unsigned>(out->port));
    }
}

}  // namespace

const char* transportKindToString(TransportKind kind) {
    switch (kind) {
        case TransportKind::MQTT_TCP:
            return "mqtt";
        case TransportKind::MQTTS_TLS:
            return "mqtts";
        case TransportKind::MQTT_WS:
            return "ws";
        case TransportKind::MQTT_WSS:
            return "wss";
        default:
            return "unknown";
    }
}

bool resolveMqttEndpoint(const char* raw_host,
                         uint16_t raw_port,
                         const EndpointDefaults& defaults,
                         ResolvedEndpoint* out) {
    if (out == nullptr) {
        return false;
    }
    *out = ResolvedEndpoint{};

    const char* source = (raw_host != nullptr && raw_host[0] != '\0') ? raw_host : defaults.default_host;
    if (source == nullptr || source[0] == '\0') {
        return false;
    }

    // Trim leading/trailing ASCII whitespace
    while (*source == ' ' || *source == '\t') {
        ++source;
    }
    size_t src_len = strlen(source);
    while (src_len > 0U && (source[src_len - 1U] == ' ' || source[src_len - 1U] == '\t')) {
        --src_len;
    }
    if (src_len == 0U) {
        return false;
    }

    bool has_explicit_scheme = false;
    TransportKind scheme_kind = TransportKind::MQTT_TCP;
    size_t offset = 0U;

    if (startsWithIgnoreCase(source, "wss://")) {
        has_explicit_scheme = true;
        scheme_kind = TransportKind::MQTT_WSS;
        offset = 6U;
    } else if (startsWithIgnoreCase(source, "ws://")) {
        has_explicit_scheme = true;
        scheme_kind = TransportKind::MQTT_WS;
        offset = 5U;
    } else if (startsWithIgnoreCase(source, "mqtts://")) {
        has_explicit_scheme = true;
        scheme_kind = TransportKind::MQTTS_TLS;
        offset = 8U;
    } else if (startsWithIgnoreCase(source, "mqtt://")) {
        has_explicit_scheme = true;
        scheme_kind = TransportKind::MQTT_TCP;
        offset = 7U;
    }

    if (offset >= src_len) {
        return false;
    }

    const char* authority_start = source + offset;
    const size_t rem_len = src_len - offset;

    // Split path if present
    const char* slash = static_cast<const char*>(memchr(authority_start, '/', rem_len));
    const size_t authority_len = (slash != nullptr)
                                     ? static_cast<size_t>(slash - authority_start)
                                     : rem_len;
    if (authority_len == 0U) {
        return false;
    }

    // Split host:port within authority
    const char* colon = static_cast<const char*>(memchr(authority_start, ':', authority_len));
    size_t host_len = authority_len;
    uint16_t uri_port = 0U;
    if (colon != nullptr) {
        host_len = static_cast<size_t>(colon - authority_start);
        const char* port_str = colon + 1U;
        const size_t port_len = authority_len - host_len - 1U;
        if (host_len == 0U || !parsePortRange(port_str, port_len, &uri_port)) {
            return false;
        }
    }

    if (host_len == 0U || host_len > ResolvedEndpoint::kMaxHostLen) {
        return false;
    }

    copyBounded(out->host, sizeof(out->host), authority_start, host_len);

    if (has_explicit_scheme) {
        out->transport = scheme_kind;
        if (uri_port > 0U) {
            out->port = uri_port;
        } else if (raw_port > 0U) {
            out->port = raw_port;
        } else {
            out->port = defaultPortForKind(scheme_kind);
        }
    } else {
        out->port = (uri_port > 0U) ? uri_port : ((raw_port > 0U) ? raw_port : defaults.default_port);
        out->transport = inferTransport(out->port, defaults.default_use_tls, defaults.default_use_ws);
    }

    out->use_tls = (out->transport == TransportKind::MQTTS_TLS ||
                    out->transport == TransportKind::MQTT_WSS);
    out->is_websocket = (out->transport == TransportKind::MQTT_WS ||
                         out->transport == TransportKind::MQTT_WSS);

    if (out->is_websocket) {
        if (slash != nullptr) {
            normalizePath(slash, rem_len - authority_len, out->path, sizeof(out->path));
        } else {
            const char* def_path =
                (defaults.default_ws_path != nullptr && defaults.default_ws_path[0] != '\0')
                    ? defaults.default_ws_path
                    : "/";
            normalizePath(def_path, strlen(def_path), out->path, sizeof(out->path));
        }
    } else {
        out->path[0] = '/';
        out->path[1] = '\0';
    }

    buildUriString(out);
    return true;
}

}  // namespace tb_mqtt_core
