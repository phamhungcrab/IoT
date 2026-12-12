#include "thingsboard_client.h"

#include <ArduinoJson.h>
#include <stdio.h>
#include <string.h>

#include "node_profile.h"

namespace node_sec_arduino {
namespace {

bool extractBoolParam(JsonVariantConst params,
                      const char* key1,
                      const char* key2,
                      const char* key3,
                      bool* out_value) {
    if (out_value == nullptr) {
        return false;
    }
    if (params.is<bool>()) {
        *out_value = params.as<bool>();
        return true;
    }
    if (params.is<int>()) {
        *out_value = (params.as<int>() > 0);
        return true;
    }
    if (params.is<JsonObjectConst>()) {
        const char* keys[3] = {key1, key2, key3};
        for (const char* key : keys) {
            if (key == nullptr) {
                continue;
            }
            JsonVariantConst v = params[key];
            if (v.is<bool>()) {
                *out_value = v.as<bool>();
                return true;
            }
            if (v.is<int>()) {
                *out_value = (v.as<int>() > 0);
                return true;
            }
        }
    }
    return false;
}

bool extractIntParam(JsonVariantConst params,
                     const char* key1,
                     const char* key2,
                     const char* key3,
                     int32_t* out_value) {
    if (out_value == nullptr) {
        return false;
    }
    if (params.is<bool>()) {
        *out_value = params.as<bool>() ? 90 : 0;
        return true;
    }
    if (params.is<int32_t>() || params.is<long>() || params.is<int>()) {
        *out_value = params.as<int32_t>();
        return true;
    }
    if (params.is<JsonObjectConst>()) {
        const char* keys[3] = {key1, key2, key3};
        for (const char* key : keys) {
            if (key == nullptr) {
                continue;
            }
            JsonVariantConst v = params[key];
            if (v.is<bool>()) {
                *out_value = v.as<bool>() ? 90 : 0;
                return true;
            }
            if (v.is<int32_t>() || v.is<long>() || v.is<int>()) {
                *out_value = v.as<int32_t>();
                return true;
            }
        }
    }
    return false;
}

const char* extractModeParam(JsonVariantConst params) {
    if (params.is<const char*>()) {
        return params.as<const char*>();
    }
    if (params.is<bool>()) {
        return params.as<bool>() ? "AWAY" : "HOME";
    }
    if (params.is<JsonObjectConst>()) {
        if (params["mode"].is<const char*>()) {
            return params["mode"].as<const char*>();
        }
        if (params["security_mode"].is<const char*>()) {
            return params["security_mode"].as<const char*>();
        }
        if (params["value"].is<const char*>()) {
            return params["value"].as<const char*>();
        }
    }
    return nullptr;
}

node_sec::CommandResult executeDispatchCommand(node_sec::SecurityController& security,
                                               JsonVariantConst params) {
    node_sec::NodeBCommand cmd;
    const char* target_str = params["target"] | "";
    const char* action_str = params["action"] | "";

    if (strcmp(target_str, "security_mode") == 0) {
        cmd.target = node_sec::CommandTarget::SECURITY_MODE;
    } else if (strcmp(target_str, "servo") == 0) {
        cmd.target = node_sec::CommandTarget::SERVO;
    } else if (strcmp(target_str, "alarm") == 0) {
        cmd.target = node_sec::CommandTarget::ALARM;
    }

    if (strcmp(action_str, "set") == 0) {
        cmd.action = node_sec::CommandAction::SET;
    } else if (strcmp(action_str, "silence") == 0) {
        cmd.action = node_sec::CommandAction::SILENCE;
    }

    JsonVariantConst val = params["value"];
    if (val.is<const char*>()) {
        node_sec::SecurityMode parsed_mode = node_sec::SecurityMode::HOME;
        if (node_sec::SecurityController::parseMode(val.as<const char*>(), &parsed_mode)) {
            cmd.mode_value = parsed_mode;
            cmd.has_mode_value = true;
        } else {
            cmd.mode_value_invalid = true;
        }
    } else if (val.is<bool>()) {
        cmd.bool_value = val.as<bool>();
        cmd.has_bool_value = true;
    } else if (val.is<int32_t>() || val.is<long>() || val.is<int>()) {
        cmd.int_value = val.as<int32_t>();
        cmd.has_int_value = true;
    }

    return security.applyCommand(cmd);
}

}  // namespace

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
    const DeserializationError error = deserializeJson(doc, payload, length);
    if (error) {
        Serial.print(F("[tb_rpc] json parse error: "));
        Serial.println(error.c_str());
        return;
    }

    const char* method = doc["method"] | "";
    JsonVariantConst params = doc["params"];
    Serial.print(F("[tb_rpc] req_id="));
    Serial.print(request_id);
    Serial.print(F(" method="));
    Serial.println(method);

    if (security_ptr_ == nullptr) {
        return;
    }

    node_sec::CommandResult res;
    res.status = node_sec::CommandStatus::REJECTED;
    res.reason = node_sec::CommandRejectReason::INVALID_TARGET;
    bool handled_query = false;

    if (strcmp(method, "setMode") == 0 || strcmp(method, "setSecurityMode") == 0) {
        const char* mode_str = extractModeParam(params);
        if (mode_str != nullptr) {
            res = security_ptr_->setModeFromString(mode_str, node_sec::TriggerSource::MQTT_COMMAND);
        } else {
            res.reason = node_sec::CommandRejectReason::INVALID_MODE;
        }
    } else if (strcmp(method, "setAlarm") == 0) {
        bool target_state = false;
        if (extractBoolParam(params, "enabled", "state", "alarm_on", &target_state)) {
            res = security_ptr_->setAlarm(target_state, node_sec::TriggerSource::MQTT_COMMAND);
        } else {
            res.reason = node_sec::CommandRejectReason::INVALID_VALUE;
        }
    } else if (strcmp(method, "silenceAlarm") == 0) {
        res = security_ptr_->setAlarm(false, node_sec::TriggerSource::MQTT_COMMAND);
    } else if (strcmp(method, "setServo") == 0 || strcmp(method, "setServoAngle") == 0) {
        int32_t target_angle = 0;
        if (extractIntParam(params, "angle", "servo_angle", "value", &target_angle)) {
            res = security_ptr_->setServoAngle(target_angle);
        } else {
            res.reason = node_sec::CommandRejectReason::INVALID_VALUE;
        }
    } else if (strcmp(method, "setValue") == 0) {
        if (params.is<const char*>()) {
            res = security_ptr_->setModeFromString(params.as<const char*>(),
                                                   node_sec::TriggerSource::MQTT_COMMAND);
        } else if (params.is<bool>()) {
            res = security_ptr_->setAlarm(params.as<bool>(), node_sec::TriggerSource::MQTT_COMMAND);
            Serial.println(F("[tb_rpc] setValue(bool) mapped to setAlarm"));
        } else if (params.is<int32_t>() || params.is<long>() || params.is<int>()) {
            res = security_ptr_->setServoAngle(params.as<int32_t>());
            Serial.println(F("[tb_rpc] setValue(int) mapped to setServoAngle"));
        } else {
            res.reason = node_sec::CommandRejectReason::INVALID_VALUE;
        }
    } else if (strcmp(method, "dispatch_command") == 0) {
        res = executeDispatchCommand(*security_ptr_, params);
    } else if (strcmp(method, "getState") == 0 ||
               strcmp(method, "getTelemetry") == 0 ||
               strcmp(method, "getValue") == 0) {
        res.status = node_sec::CommandStatus::APPLIED;
        res.reason = node_sec::CommandRejectReason::NONE;
        handled_query = true;
    } else {
        Serial.print(F("[tb_rpc] unknown method: "));
        Serial.println(method);
    }

    const bool applied = (res.status == node_sec::CommandStatus::APPLIED);
    if (applied) {
        ++stats_.rpc_applied_count;
    }

    if (!handled_query && applied) {
        const node_sec::StepOutcome& outcome = res.outcome;
        if (outcome.mode_changed || outcome.alarm_triggered ||
            outcome.alarm_cleared || outcome.servo_moved) {
            rpc_state_dirty_ = true;
            rpc_trigger_source_ = "mqtt_command";
            if (outcome.alarm_triggered) {
                rpc_event_type_ = "alarm_triggered";
            } else if (outcome.alarm_cleared) {
                rpc_event_type_ = "alarm_cleared";
            } else if (outcome.mode_changed) {
                rpc_event_type_ = "security_mode_changed";
            } else if (outcome.servo_moved) {
                rpc_event_type_ = "servo_moved";
            }
        }
    }

    // Two-way RPC response
    char resp_topic[64];
    snprintf(resp_topic, sizeof(resp_topic), "%s%s",
             thingsboard_config::kTopicRpcResponsePrefix, request_id);

    const node_sec::SecurityState& current_state = security_ptr_->state();
    JsonDocument resp_doc;
    resp_doc["success"] = applied;
    resp_doc["method"] = method;
    resp_doc["reason"] = node_sec::SecurityController::rejectReasonToString(res.reason);
    resp_doc["security_mode"] = node_sec::SecurityController::modeToString(current_state.mode);
    resp_doc["motion_detected"] = current_state.motion_detected;
    resp_doc["alarm_on"] = current_state.alarm_on;
    resp_doc["servo_angle"] = current_state.servo_angle;

    char resp_buf[256];
    serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
    mqtt_client_.publish(resp_topic, resp_buf);

    Serial.print(F("[tb_rpc] response sent: "));
    Serial.println(resp_buf);
}

bool ThingsBoardClient::reconnect(uint32_t now_ms, const node_sec::SecurityState& state) {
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
        force_telemetry_ = true;

        mqtt_client_.subscribe(thingsboard_config::kTopicRpcRequestPattern);
        sendClientAttributes(state);
        return true;
    }

    Serial.print(F("[tb_mqtt] connect failed, rc="));
    Serial.println(mqtt_client_.state());
    return false;
}

void ThingsBoardClient::sendClientAttributes(const node_sec::SecurityState& state) {
    JsonDocument attr_doc;
    attr_doc["node_id"] = node_profile::kNodeId;
    attr_doc["role"] = node_profile::kNodeRole;
    attr_doc["env"] = node_profile::kBuildEnvName;
    attr_doc["motion_sensor"] = node_profile::kExpectedMotionSensor;
    attr_doc["buzzer"] = node_profile::kExpectedBuzzer;
    attr_doc["servo"] = node_profile::kExpectedServo;
    attr_doc["firmware_version"] = "1.0.0";
    attr_doc["mqtt_transport"] = "thingsboard_v1";
    attr_doc["security_mode"] = node_sec::SecurityController::modeToString(state.mode);
    attr_doc["motion_detected"] = state.motion_detected;
    attr_doc["alarm_on"] = state.alarm_on;
    attr_doc["servo_angle"] = state.servo_angle;

    char attr_buf[384];
    serializeJson(attr_doc, attr_buf, sizeof(attr_buf));
    mqtt_client_.publish(thingsboard_config::kTopicAttributes, attr_buf);

    Serial.print(F("[tb_mqtt] client attributes sent: "));
    Serial.println(attr_buf);
}

void ThingsBoardClient::sendTelemetry(uint32_t now_ms,
                                      const node_sec::SecurityState& state,
                                      const char* event_type,
                                      const char* trigger_source) {
    JsonDocument doc;
    doc["security_mode"] = node_sec::SecurityController::modeToString(state.mode);
    doc["motion_detected"] = state.motion_detected;
    doc["alarm_on"] = state.alarm_on;
    doc["servo_angle"] = state.servo_angle;
    doc["uptime_ms"] = now_ms;
    if (event_type != nullptr && event_type[0] != '\0') {
        doc["event_type"] = event_type;
    }
    if (trigger_source != nullptr && trigger_source[0] != '\0') {
        doc["trigger_source"] = trigger_source;
    }

    char buf[320];
    serializeJson(doc, buf, sizeof(buf));
    mqtt_client_.publish(thingsboard_config::kTopicTelemetry, buf);

    last_telemetry_ms_ = now_ms;
    ++stats_.telemetry_sent_count;

    Serial.print(F("[tb_mqtt] telemetry published: "));
    Serial.println(buf);
}

void ThingsBoardClient::tick(uint32_t now_ms,
                             bool wifi_connected,
                             node_sec::SecurityController& security,
                             bool state_changed,
                             const char* event_type,
                             const char* trigger_source) {
    security_ptr_ = &security;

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
            reconnect(now_ms, security.state());
        }
        return;
    }

    // MQTT is connected; process incoming RPCs first so state updates reflect immediately.
    mqtt_client_.loop();

    const bool interval_elapsed =
        (now_ms - last_telemetry_ms_ >= thingsboard_config::kTelemetryIntervalMs);
    if (force_telemetry_ || interval_elapsed || state_changed || rpc_state_dirty_) {
        const char* effective_event =
            (event_type != nullptr) ? event_type : rpc_event_type_;
        const char* effective_source =
            (trigger_source != nullptr) ? trigger_source : rpc_trigger_source_;

        sendTelemetry(now_ms, security.state(), effective_event, effective_source);
        if (state_changed || rpc_state_dirty_) {
            sendClientAttributes(security.state());
        }
        force_telemetry_ = false;
        rpc_state_dirty_ = false;
        rpc_event_type_ = nullptr;
        rpc_trigger_source_ = nullptr;
    }
}

}  // namespace node_sec_arduino
