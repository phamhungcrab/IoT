#pragma once

#include <stdint.h>

#if __has_include("secrets.h")
#include "secrets.h"
#endif

#include "tb_root_ca.h"

#if defined(TB_USE_TLS)
#if (TB_USE_TLS != 0)
#define TB_EFFECTIVE_USE_TLS 1
#else
#define TB_EFFECTIVE_USE_TLS 0
#endif
#elif defined(NODE_ENV_REAL)
#define TB_EFFECTIVE_USE_TLS 1
#else
#define TB_EFFECTIVE_USE_TLS 0
#endif

namespace thingsboard_config {

constexpr bool kUseTls = (TB_EFFECTIVE_USE_TLS != 0);

#if defined(TB_SERVER)
constexpr const char* kServer = TB_SERVER;
#elif defined(NODE_ENV_REAL)
constexpr const char* kServer = "broker.taika.id.vn";
#else
constexpr const char* kServer = "mqtt.thingsboard.cloud";
#endif

#if defined(TB_PORT)
constexpr uint16_t kPort = static_cast<uint16_t>(TB_PORT);
#else
constexpr uint16_t kPort = kUseTls ? 443U : 1883U;
#endif

#if defined(TB_USE_WS)
constexpr bool kUseWs = (TB_USE_WS != 0);
#else
constexpr bool kUseWs = kUseTls;
#endif

#if defined(TB_WS_PATH)
constexpr const char* kWsPath = TB_WS_PATH;
#else
constexpr const char* kWsPath = "/";
#endif

#if defined(TB_WS_SUBPROTOCOL)
constexpr const char* kWsSubprotocol = TB_WS_SUBPROTOCOL;
#else
constexpr const char* kWsSubprotocol = "binary";
#endif

#if defined(TB_USE_BUILTIN_CA_BUNDLE)
constexpr bool kUseBuiltinCaBundle = (TB_USE_BUILTIN_CA_BUNDLE != 0);
#else
constexpr bool kUseBuiltinCaBundle = true;
#endif

constexpr uint16_t kKeepAliveSec = 30U;

#if defined(TB_HTTP_SERVER)
constexpr const char* kHttpServer = TB_HTTP_SERVER;
#elif defined(NODE_ENV_REAL)
constexpr const char* kHttpServer = "thingsboard.taika.id.vn";
#else
constexpr const char* kHttpServer = "";
#endif

#if defined(TB_HTTP_PORT)
constexpr uint16_t kHttpPort = static_cast<uint16_t>(TB_HTTP_PORT);
#else
constexpr uint16_t kHttpPort = kUseTls ? 443U : 8080U;
#endif

#if defined(TB_DEVICE_NAME)
constexpr const char* kDeviceName = TB_DEVICE_NAME;
#else
constexpr const char* kDeviceName = "";
#endif

#if defined(TB_PROVISION_KEY)
constexpr const char* kProvisionKey = TB_PROVISION_KEY;
#else
constexpr const char* kProvisionKey = "";
#endif

#if defined(TB_PROVISION_SECRET)
constexpr const char* kProvisionSecret = TB_PROVISION_SECRET;
#else
constexpr const char* kProvisionSecret = "";
#endif

#if defined(TB_ACCESS_TOKEN)
constexpr const char* kAccessToken = TB_ACCESS_TOKEN;
#else
// Placeholder token - uu tien cap phat qua Device Provisioning & luu trong NVS
constexpr const char* kAccessToken = "NODE_B_ACCESS_TOKEN";
#endif

// Prefix Client ID nhan dang phien ket noi MQTT cua Node B (se ghep them MAC chip)
#if defined(NODE_ENV_SIM)
constexpr const char* kClientId = "node-b-sec-sim";
#else
constexpr const char* kClientId = "node-b-sec-real";
#endif

// Chu ky gui Telemetry dinh ky (ms)
constexpr uint32_t kTelemetryIntervalMs = 5000UL;

// Thoi gian cho thu ket noi lai MQTT khi mat mang (ms)
constexpr uint32_t kReconnectIntervalMs = 5000UL;

// Tham so ThingsBoard Device Provisioning
constexpr const char* kProvisionUsername = "provision";
constexpr const char* kTopicProvisionRequest = "/provision/request";
constexpr const char* kTopicProvisionResponse = "/provision/response";
constexpr uint32_t kProvisionSubscribeSettleMs = 150UL;
constexpr uint32_t kProvisionResponseTimeoutMs = 10000UL;
constexpr uint32_t kProvisionBackoffInitialMs = 2000UL;
constexpr uint32_t kProvisionBackoffMaxMs = 60000UL;

// Tham so dong bo SNTP truoc TLS handshake
constexpr uint32_t kSntpWaitTimeoutMs = 5000UL;
constexpr int64_t kMinValidEpochSec = 1735689600LL;  // 2025-01-01T00:00:00Z

// Topic chuan ThingsBoard Device MQTT API
constexpr const char* kTopicTelemetry = "v1/devices/me/telemetry";
constexpr const char* kTopicAttributes = "v1/devices/me/attributes";
constexpr const char* kTopicAttributesRequestPrefix = "v1/devices/me/attributes/request/";
constexpr const char* kTopicAttributesResponsePattern = "v1/devices/me/attributes/response/+";
constexpr const char* kTopicAttributesResponsePrefix = "v1/devices/me/attributes/response/";
constexpr const char* kTopicRpcRequestPattern = "v1/devices/me/rpc/request/+";
constexpr const char* kTopicRpcRequestPrefix = "v1/devices/me/rpc/request/";
constexpr const char* kTopicRpcResponsePrefix = "v1/devices/me/rpc/response/";

// Shared Attribute keys requested on connect (ThingsBoard OTA metadata)
constexpr const char* kSharedAttrRequestPayload =
    "{\"sharedKeys\":\"fw_title,fw_version,fw_size,fw_checksum,fw_checksum_algorithm,fw_url,fw_tag\"}";

}  // namespace thingsboard_config
