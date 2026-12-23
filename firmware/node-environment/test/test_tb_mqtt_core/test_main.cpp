#include <unity.h>

#include <cstring>

#include "tb_mqtt_core.h"

namespace {

tb_mqtt_core::EndpointDefaults makeRealDefaults() {
    tb_mqtt_core::EndpointDefaults d{};
    d.default_host = "broker.taika.id.vn";
    d.default_port = 443U;
    d.default_use_tls = true;
    d.default_use_ws = true;
    d.default_ws_path = "/";
    return d;
}

tb_mqtt_core::EndpointDefaults makeSimDefaults() {
    tb_mqtt_core::EndpointDefaults d{};
    d.default_host = "mqtt.thingsboard.cloud";
    d.default_port = 1883U;
    d.default_use_tls = false;
    d.default_use_ws = false;
    d.default_ws_path = "/";
    return d;
}

}  // namespace

void setUp() {}
void tearDown() {}

void test_real_defaults_resolve_to_wss_443_root() {
    tb_mqtt_core::ResolvedEndpoint ep{};
    TEST_ASSERT_TRUE(tb_mqtt_core::resolveMqttEndpoint(nullptr, 0U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_WSS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_EQUAL_STRING("broker.taika.id.vn", ep.host);
    TEST_ASSERT_EQUAL_UINT16(443U, ep.port);
    TEST_ASSERT_EQUAL_STRING("/", ep.path);
    TEST_ASSERT_TRUE(ep.use_tls);
    TEST_ASSERT_TRUE(ep.is_websocket);
    TEST_ASSERT_EQUAL_STRING("wss://broker.taika.id.vn/", ep.uri);
}

void test_ble_bare_host_and_port_443_resolve_to_wss() {
    tb_mqtt_core::ResolvedEndpoint ep{};
    TEST_ASSERT_TRUE(
        tb_mqtt_core::resolveMqttEndpoint("broker.taika.id.vn", 443U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_WSS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_EQUAL_STRING("broker.taika.id.vn", ep.host);
    TEST_ASSERT_EQUAL_UINT16(443U, ep.port);
    TEST_ASSERT_EQUAL_STRING("/", ep.path);
    TEST_ASSERT_EQUAL_STRING("wss://broker.taika.id.vn/", ep.uri);
}

void test_explicit_wss_uri_parses_scheme_host_port_and_path() {
    tb_mqtt_core::ResolvedEndpoint ep{};
    TEST_ASSERT_TRUE(
        tb_mqtt_core::resolveMqttEndpoint("wss://broker.taika.id.vn/", 0U, makeSimDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_WSS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_EQUAL_STRING("broker.taika.id.vn", ep.host);
    TEST_ASSERT_EQUAL_UINT16(443U, ep.port);
    TEST_ASSERT_EQUAL_STRING("/", ep.path);
    TEST_ASSERT_TRUE(ep.use_tls);
    TEST_ASSERT_TRUE(ep.is_websocket);

    TEST_ASSERT_TRUE(tb_mqtt_core::resolveMqttEndpoint(
        "wss://broker.example.com:8443/mqtt", 0U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_WSS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_EQUAL_STRING("broker.example.com", ep.host);
    TEST_ASSERT_EQUAL_UINT16(8443U, ep.port);
    TEST_ASSERT_EQUAL_STRING("/mqtt", ep.path);
    TEST_ASSERT_EQUAL_STRING("wss://broker.example.com:8443/mqtt", ep.uri);
}

void test_legacy_tcp_ssl_and_ws_ports_still_supported() {
    tb_mqtt_core::ResolvedEndpoint ep{};

    TEST_ASSERT_TRUE(
        tb_mqtt_core::resolveMqttEndpoint("192.168.1.50", 1883U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_TCP),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_FALSE(ep.use_tls);
    TEST_ASSERT_FALSE(ep.is_websocket);
    TEST_ASSERT_EQUAL_STRING("mqtt://192.168.1.50:1883", ep.uri);

    TEST_ASSERT_TRUE(
        tb_mqtt_core::resolveMqttEndpoint("mqtt.thingsboard.cloud", 8883U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTTS_TLS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_TRUE(ep.use_tls);
    TEST_ASSERT_FALSE(ep.is_websocket);
    TEST_ASSERT_EQUAL_STRING("mqtts://mqtt.thingsboard.cloud:8883", ep.uri);

    TEST_ASSERT_TRUE(
        tb_mqtt_core::resolveMqttEndpoint("ws://local.broker:9001/ws", 0U, makeRealDefaults(), &ep));
    TEST_ASSERT_EQUAL_UINT8(static_cast<uint8_t>(tb_mqtt_core::TransportKind::MQTT_WS),
                            static_cast<uint8_t>(ep.transport));
    TEST_ASSERT_FALSE(ep.use_tls);
    TEST_ASSERT_TRUE(ep.is_websocket);
    TEST_ASSERT_EQUAL_UINT16(9001U, ep.port);
    TEST_ASSERT_EQUAL_STRING("/ws", ep.path);
}

void test_invalid_inputs_fail_safely() {
    tb_mqtt_core::ResolvedEndpoint ep{};
    tb_mqtt_core::EndpointDefaults empty_defaults{};
    TEST_ASSERT_FALSE(tb_mqtt_core::resolveMqttEndpoint("", 0U, empty_defaults, &ep));
    TEST_ASSERT_FALSE(
        tb_mqtt_core::resolveMqttEndpoint("wss://", 0U, makeRealDefaults(), &ep));
    TEST_ASSERT_FALSE(
        tb_mqtt_core::resolveMqttEndpoint("wss://host:70000/", 0U, makeRealDefaults(), &ep));
    TEST_ASSERT_FALSE(
        tb_mqtt_core::resolveMqttEndpoint("broker.taika.id.vn", 443U, makeRealDefaults(), nullptr));
}

int main() {
    UNITY_BEGIN();
    RUN_TEST(test_real_defaults_resolve_to_wss_443_root);
    RUN_TEST(test_ble_bare_host_and_port_443_resolve_to_wss);
    RUN_TEST(test_explicit_wss_uri_parses_scheme_host_port_and_path);
    RUN_TEST(test_legacy_tcp_ssl_and_ws_ports_still_supported);
    RUN_TEST(test_invalid_inputs_fail_safely);
    return UNITY_END();
}
