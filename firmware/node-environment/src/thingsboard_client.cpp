#include "thingsboard_client.h"

#include <ArduinoJson.h>
#include <string.h>

#include "node_profile.h"

namespace node_env {

ThingsBoardClient* ThingsBoardClient::instance_ = nullptr;

ThingsBoardClient::ThingsBoardClient()
    : wifi_client_(),
      mqtt_client_(wifi_client_) {
    instance_ = this;
}

void ThingsBoardClient::begin() {
    mqtt_client_.setServer(thingsboard_config::kServer, thingsboard_config::kPort);
    mqtt_client_.setCallback(ThingsBoardClient::onMqttMessageStatic);
    mqtt_client_.setBufferSize(512);
}

bool ThingsBoardClient::isConnected() {
    return mqtt_client_.connected();
}

void ThingsBoardClient::onMqttMessageStatic(char* topic, uint8_t* payload, unsigned int length) {
    if (instance_ != nullptr) {
        instance_->onMqttMessage(topic, payload, length);
    }
}

void ThingsBoardClient::onMqttMessage(char* topic, uint8_t* payload, unsigned int length) {
    if (topic == nullptr || payload == nullptr || length == 0) {
        return;
    }

    const size_t prefix_len = strlen(thingsboard_config::kTopicRpcRequestPrefix);
    if (strncmp(topic, thingsboard_config::kTopicRpcRequestPrefix, prefix_len) == 0) {
        const char* request_id = topic + prefix_len;
        handleRpcRequest(request_id, payload, length);
    }
}

void ThingsBoardClient::handleRpcRequest(const char* request_id,
                                        const uint8_t* payload,
                                        unsigned int length) {
    ++stats_.rpc_received_count;

    JsonDocument doc;
    DeserializationError error = deserializeJson(doc, payload, length);
    if (error) {
        Serial.print(F("[tb_rpc] json parse error: "));
        Serial.println(error.c_str());
        return;
    }

    const char* method = doc["method"] | "";
    Serial.print(F("[tb_rpc] req_id="));
    Serial.print(request_id);
    Serial.print(F(" method="));
    Serial.println(method);

    if (automation_ptr_ == nullptr) {
        return;
    }

    bool applied = false;
    if (strcmp(method, "setLamp") == 0) {
        bool target_state = false;
        if (doc["params"].is<bool>()) {
            target_state = doc["params"].as<bool>();
        } else if (doc["params"]["enabled"].is<bool>()) {
            target_state = doc["params"]["enabled"].as<bool>();
        } else if (doc["params"]["state"].is<bool>()) {
            target_state = doc["params"]["state"].as<bool>();
        } else if (doc["params"].is<int>()) {
            target_state = (doc["params"].as<int>() > 0);
        }
        CommandResult res = automation_ptr_->setLampManual(target_state);
        applied = (res.status == CommandStatus::APPLIED);
    } else if (strcmp(method, "setFan") == 0) {
        bool target_state = false;
        if (doc["params"].is<bool>()) {
            target_state = doc["params"].as<bool>();
        } else if (doc["params"]["enabled"].is<bool>()) {
            target_state = doc["params"]["enabled"].as<bool>();
        } else if (doc["params"]["state"].is<bool>()) {
            target_state = doc["params"]["state"].as<bool>();
        } else if (doc["params"].is<int>()) {
            target_state = (doc["params"].as<int>() > 0);
        }
        CommandResult res = automation_ptr_->setFanManual(target_state);
        applied = (res.status == CommandStatus::APPLIED);
    } else if (strcmp(method, "setValue") == 0) {
        // Default ThingsBoard switch widget often invokes setValue with true/false.
        // Map to controlling lamp by default.
        bool target_state = doc["params"].as<bool>();
        CommandResult res = automation_ptr_->setLampManual(target_state);
        applied = (res.status == CommandStatus::APPLIED);
        Serial.println(F("[tb_rpc] setValue mapped to setLamp"));
    } else if (strcmp(method, "setMode") == 0) {
        const char* mode_str = doc["params"].is<const char*>()
                                   ? doc["params"].as<const char*>()
                                   : doc["params"]["mode"].as<const char*>();
        if (mode_str != nullptr) {
            CommandResult res = automation_ptr_->setModeFromString(mode_str);
            applied = (res.status == CommandStatus::APPLIED);
        }
    } else if (strcmp(method, "getState") == 0 || strcmp(method, "getTelemetry") == 0) {
        applied = true;
    } else {
        Serial.print(F("[tb_rpc] unknown method: "));
        Serial.println(method);
    }

    if (applied) {
        ++stats_.rpc_applied_count;
    }

    // Two-way RPC response
    char resp_topic[64];
    snprintf(resp_topic, sizeof(resp_topic), "%s%s",
             thingsboard_config::kTopicRpcResponsePrefix, request_id);

    const AutomationState& current_state = automation_ptr_->state();
    JsonDocument resp_doc;
    resp_doc["success"] = applied;
    resp_doc["method"] = method;
    resp_doc["mode"] = AutomationController::modeToString(current_state.mode);
    resp_doc["lamp_on"] = current_state.lamp_on;
    resp_doc["fan_on"] = current_state.fan_on;

    char resp_buf[256];
    serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
    mqtt_client_.publish(resp_topic, resp_buf);

    Serial.print(F("[tb_rpc] response sent: "));
    Serial.println(resp_buf);
}

bool ThingsBoardClient::reconnect(uint32_t now_ms) {
    last_reconnect_attempt_ms_ = now_ms;

    Serial.print(F("[tb_mqtt] connecting to "));
    Serial.print(thingsboard_config::kServer);
    Serial.print(F(":"));
    Serial.print(thingsboard_config::kPort);
    Serial.print(F(" token="));
    Serial.print(thingsboard_config::kAccessToken[0]);
    Serial.println(F("*** ..."));

    // ThingsBoard MQTT uses Access Token as Username; password is empty/null.
    if (mqtt_client_.connect(thingsboard_config::kClientId,
                             thingsboard_config::kAccessToken,
                             nullptr)) {
        Serial.println(F("[tb_mqtt] connected successfully!"));
        ++stats_.connect_count;
        was_connected_ = true;

        // Subscribe to RPC commands
        mqtt_client_.subscribe(thingsboard_config::kTopicRpcRequestPattern);

        // Send metadata attributes upon connecting
        sendClientAttributes();
        return true;
    }

    Serial.print(F("[tb_mqtt] connect failed, rc="));
    Serial.println(mqtt_client_.state());
    return false;
}

void ThingsBoardClient::sendClientAttributes() {
    JsonDocument attr_doc;
    attr_doc["node_id"] = node_profile::kNodeId;
    attr_doc["role"] = node_profile::kNodeRole;
    attr_doc["env"] = node_profile::kBuildEnvName;
    attr_doc["temp_sensor"] = node_profile::kExpectedTempHumSensor;
    attr_doc["light_sensor"] = node_profile::kExpectedLightSensor;
    attr_doc["firmware_version"] = "1.0.0";
    attr_doc["mqtt_transport"] = "thingsboard_v1";

    char attr_buf[256];
    serializeJson(attr_doc, attr_buf, sizeof(attr_buf));
    mqtt_client_.publish(thingsboard_config::kTopicAttributes, attr_buf);

    Serial.print(F("[tb_mqtt] client attributes sent: "));
    Serial.println(attr_buf);
}

void ThingsBoardClient::sendTelemetry(uint32_t now_ms,
                                      const AutomationState& auto_state,
                                      const TelemetrySnapshot& telemetry) {
    JsonDocument doc;
    if (telemetry.temp_hum_valid) {
        doc["temperature_c"] = serialized(String(telemetry.temperature_c, 1));
        doc["humidity_pct"] = serialized(String(telemetry.humidity_pct, 1));
    }
    if (telemetry.light_valid) {
        doc["light_lux"] = serialized(String(telemetry.light_lux, 1));
    }
    doc["lamp_on"] = auto_state.lamp_on;
    doc["fan_on"] = auto_state.fan_on;
    doc["mode"] = AutomationController::modeToString(auto_state.mode);
    doc["sensor_health"] = AutomationController::healthToString(auto_state.sensor_health);
    doc["uptime_ms"] = now_ms;

    char buf[256];
    serializeJson(doc, buf, sizeof(buf));
    mqtt_client_.publish(thingsboard_config::kTopicTelemetry, buf);

    last_telemetry_ms_ = now_ms;
    ++stats_.telemetry_sent_count;

    Serial.print(F("[tb_mqtt] telemetry published: "));
    Serial.println(buf);
}

void ThingsBoardClient::tick(uint32_t now_ms,
                             bool wifi_connected,
                             AutomationController& automation,
                             const TelemetrySnapshot& telemetry,
                             bool state_changed) {
    automation_ptr_ = &automation;

    if (!wifi_connected) {
        if (was_connected_) {
            Serial.println(F("[tb_mqtt] wifi disconnected, dropping mqtt state"));
            ++stats_.disconnect_count;
            was_connected_ = false;
        }
        return;
    }

    if (!mqtt_client_.connected()) {
        if (was_connected_) {
            Serial.println(F("[tb_mqtt] connection lost"));
            ++stats_.disconnect_count;
            was_connected_ = false;
        }

        if (now_ms - last_reconnect_attempt_ms_ >= thingsboard_config::kReconnectIntervalMs) {
            reconnect(now_ms);
        }
        return;
    }

    // MQTT is connected
    mqtt_client_.loop();

    const bool interval_elapsed =
        (now_ms - last_telemetry_ms_ >= thingsboard_config::kTelemetryIntervalMs);
    if (interval_elapsed || state_changed) {
        sendTelemetry(now_ms, automation.state(), telemetry);
    }
}

}  // namespace node_env
