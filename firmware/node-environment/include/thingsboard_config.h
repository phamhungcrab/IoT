#pragma once

#include <stdint.h>

#if __has_include("secrets.h")
#include "secrets.h"
#endif

namespace thingsboard_config {

#if defined(TB_SERVER)
constexpr const char* kServer = TB_SERVER;
#else
constexpr const char* kServer = "mqtt.thingsboard.cloud";
#endif

#if defined(TB_PORT)
constexpr uint16_t kPort = static_cast<uint16_t>(TB_PORT);
#else
constexpr uint16_t kPort = 1883U;
#endif

#if defined(TB_ACCESS_TOKEN)
constexpr const char* kAccessToken = TB_ACCESS_TOKEN;
#else
// Placeholder token - người dùng có thể tạo secrets.h để thay thế token thật
constexpr const char* kAccessToken = "NODE_A_ACCESS_TOKEN";
#endif

// Client ID nhận dạng phiên kết nối MQTT của Node A
constexpr const char* kClientId = "node-a-env-sim";

// Chu kỳ gửi Telemetry định kỳ (ms)
constexpr uint32_t kTelemetryIntervalMs = 5000UL;

// Thời gian chờ thử kết nối lại MQTT khi mất mạng (ms)
constexpr uint32_t kReconnectIntervalMs = 5000UL;

// Topic chuẩn ThingsBoard Device MQTT API
constexpr const char* kTopicTelemetry = "v1/devices/me/telemetry";
constexpr const char* kTopicAttributes = "v1/devices/me/attributes";
constexpr const char* kTopicRpcRequestPattern = "v1/devices/me/rpc/request/+";
constexpr const char* kTopicRpcRequestPrefix = "v1/devices/me/rpc/request/";
constexpr const char* kTopicRpcResponsePrefix = "v1/devices/me/rpc/response/";

}  // namespace thingsboard_config
