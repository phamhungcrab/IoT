#include "thingsboard_client.h"

#include <ArduinoJson.h>
#include <memory>
#include <new>
#include <stdio.h>
#include <string.h>
#include <time.h>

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

ThingsBoardClient::ThingsBoardClient() = default;

void ThingsBoardClient::configureMqttTransport(const tb_auth::RuntimeNetworkConfig* runtime_cfg) {
    mqtt_transport_.stopAndDestroy();
    was_connected_ = false;

    tb_mqtt_core::EndpointDefaults defaults{};
    defaults.default_host = thingsboard_config::kServer;
    defaults.default_port = thingsboard_config::kPort;
    defaults.default_use_tls = thingsboard_config::kUseTls;
    defaults.default_use_ws = thingsboard_config::kUseWs;
    defaults.default_ws_path = thingsboard_config::kWsPath;

    const char* raw_host =
        (runtime_cfg != nullptr && runtime_cfg->hasMqttHost()) ? runtime_cfg->mqtt_host
                                                               : thingsboard_config::kServer;
    const uint16_t raw_port =
        (runtime_cfg != nullptr && runtime_cfg->mqtt_port > 0U) ? runtime_cfg->mqtt_port : 0U;

    if (!tb_mqtt_core::resolveMqttEndpoint(raw_host, raw_port, defaults, &resolved_endpoint_)) {
        tb_mqtt_core::resolveMqttEndpoint(
            thingsboard_config::kServer, thingsboard_config::kPort, defaults, &resolved_endpoint_);
    }
}

void ThingsBoardClient::begin() {
    const uint64_t mac = ESP.getEfuseMac();
    const uint16_t mac_suffix = static_cast<uint16_t>((mac >> 32) ^ (mac & 0xFFFFULL));
    snprintf(client_id_, sizeof(client_id_), "%s-%s-%04x",
             node_profile::kNodeId, node_profile::kBuildEnvName, mac_suffix);

    tb_auth::RuntimeNetworkConfig runtime_cfg{};
    nvs_store_.loadRuntimeConfig(&runtime_cfg);
    configureMqttTransport(&runtime_cfg);

    tb_auth::ProvisioningConfig prov_cfg;
    prov_cfg.device_name = pki_signer_.isProvisioned() ? pki_signer_.material().serial_number
                                                       : thingsboard_config::kDeviceName;
    prov_cfg.provision_key = thingsboard_config::kProvisionKey;
    prov_cfg.provision_secret = thingsboard_config::kProvisionSecret;
    prov_cfg.fallback_access_token = thingsboard_config::kAccessToken;
    prov_cfg.enable_mqtt_provisioning = false;
    prov_cfg.subscribe_settle_ms = thingsboard_config::kProvisionSubscribeSettleMs;
    prov_cfg.response_timeout_ms = thingsboard_config::kProvisionResponseTimeoutMs;
    prov_cfg.backoff_initial_ms = thingsboard_config::kProvisionBackoffInitialMs;
    prov_cfg.backoff_max_ms = thingsboard_config::kProvisionBackoffMaxMs;
    provision_mgr_.begin(prov_cfg, nvs_store_);

    Serial.print(F("[tb_auth] phase="));
    Serial.print(tb_auth::ProvisioningManager::phaseToString(provision_mgr_.phase()));
    Serial.print(F(" source="));
    Serial.print(tb_auth::ProvisioningManager::sourceToString(provision_mgr_.credentialSource()));
    Serial.print(F(" device="));
    Serial.print(provision_mgr_.deviceName()[0] != '\0' ? provision_mgr_.deviceName() : "<unset>");
    Serial.print(F(" tls="));
    Serial.print(resolved_endpoint_.use_tls ? F("true") : F("false"));
    Serial.print(F(" uri="));
    Serial.print(resolved_endpoint_.uri);
    Serial.print(F(" client_id="));
    Serial.println(client_id_);
    if (provision_mgr_.status().device_name_mismatch_cleared) {
        Serial.println(F("[tb_auth] NVS device_name mismatch detected; cleared stale token"));
    }
    Serial.print(F("[pki] provisioned="));
    if (pki_signer_.isProvisioned()) {
        const auto& mat = pki_signer_.material();
        Serial.print(F("true sn="));
        Serial.print(mat.serial_number);
        Serial.print(F(" model="));
        Serial.println(mat.model_code);
    } else {
        Serial.println(F("false (copy device_pki_provision.h to include/)"));
    }
    Serial.println(F("[tb_auth] commands: TB_RESET_AUTH | PKI_INFO | PKI_SIGN <nonce> | TB_SET_CONFIG <json> | TB_SHOW_CONFIG"));
}

bool ThingsBoardClient::isConnected() {
    return (provision_mgr_.phase() == tb_auth::AuthPhase::READY_OPERATIONAL) &&
           mqtt_transport_.isConnected();
}

void ThingsBoardClient::resetProvisionedCredentials() {
    mqtt_transport_.stopAndDestroy();
    was_connected_ = false;
    provision_mgr_.resetCredentials(nvs_store_);
    configureMqttTransport(nullptr);
    pending_wifi_reconfig_ = false;
    Serial.print(F("[tb_auth] credentials cleared; new phase="));
    Serial.println(tb_auth::ProvisioningManager::phaseToString(provision_mgr_.phase()));
}

bool ThingsBoardClient::applyRuntimeConfigJson(const char* json, size_t json_len) {
    tb_auth::RuntimeNetworkConfig parsed{};
    if (!tb_auth::parseRuntimeConfigJson(json, json_len, &parsed)) {
        return false;
    }

    const char* default_dev =
        pki_signer_.isProvisioned() ? pki_signer_.material().serial_number : node_profile::kNodeId;
    const char* target_dev =
        (parsed.device_name[0] != '\0') ? parsed.device_name : default_dev;

    if (!provision_mgr_.applyExternalToken(target_dev, parsed.access_token, nvs_store_)) {
        return false;
    }

    const bool net_saved = nvs_store_.saveNetworkConfig(parsed);
    tb_auth::RuntimeNetworkConfig merged{};
    if (nvs_store_.loadRuntimeConfig(&merged)) {
        configureMqttTransport(&merged);
    } else {
        configureMqttTransport(&parsed);
    }

    if (parsed.hasWifiSsid()) {
        pending_runtime_cfg_ = parsed;
        pending_wifi_reconfig_ = true;
    }

    Serial.print(F("[tb_cfg] runtime config applied: nvs_net_saved="));
    Serial.print(net_saved ? F("true") : F("false"));
    Serial.print(F(" uri="));
    Serial.print(resolved_endpoint_.uri);
    Serial.print(F(" tls="));
    Serial.print(resolved_endpoint_.use_tls ? F("true") : F("false"));
    Serial.print(F(" wifi_update="));
    Serial.println(parsed.hasWifiSsid() ? F("true") : F("false"));
    return true;
}

bool ThingsBoardClient::consumePendingWifiReconfig(tb_auth::RuntimeNetworkConfig* out_cfg) {
    if (!pending_wifi_reconfig_ || out_cfg == nullptr) {
        return false;
    }
    *out_cfg = pending_runtime_cfg_;
    pending_wifi_reconfig_ = false;
    return true;
}

void ThingsBoardClient::logCurrentConfig() const {
    tb_auth::RuntimeNetworkConfig stored{};
    nvs_store_.loadRuntimeConfig(&stored);
    const char* tok = provision_mgr_.accessToken();
    Serial.print(F("[tb_cfg] phase="));
    Serial.print(tb_auth::ProvisioningManager::phaseToString(provision_mgr_.phase()));
    Serial.print(F(" device="));
    Serial.print(provision_mgr_.deviceName()[0] != '\0' ? provision_mgr_.deviceName() : "<unset>");
    Serial.print(F(" wifi_ssid="));
    Serial.print(stored.hasWifiSsid() ? stored.wifi_ssid : "<unset>");
    Serial.print(F(" uri="));
    Serial.print(resolved_endpoint_.uri);
    Serial.print(F(" tls="));
    Serial.print(resolved_endpoint_.use_tls ? F("true") : F("false"));
    Serial.print(F(" token="));
    if (tok != nullptr && tok[0] != '\0') {
        Serial.print(tok[0]);
        Serial.println(F("***"));
    } else {
        Serial.println(F("<unset>"));
    }
}

void ThingsBoardClient::pollSerialAuthCommands() {
    while (Serial.available() > 0) {
        const int ch = Serial.read();
        if (ch < 0) {
            break;
        }
        if (ch == '\r' || ch == '\n') {
            if (serial_cmd_len_ > 0U) {
                serial_cmd_buf_[serial_cmd_len_] = '\0';
                if (strcmp(serial_cmd_buf_, "TB_RESET_AUTH") == 0) {
                    resetProvisionedCredentials();
                } else if (strcmp(serial_cmd_buf_, "PKI_INFO") == 0) {
                    if (!pki_signer_.isProvisioned()) {
                        Serial.println(F("[pki] not provisioned (missing device_pki_provision.h)"));
                    } else {
                        const auto& mat = pki_signer_.material();
                        Serial.print(F("[pki] sn="));
                        Serial.print(mat.serial_number);
                        Serial.print(F(" model="));
                        Serial.print(mat.model_code);
                        Serial.print(F(" cert_sn="));
                        Serial.print(mat.cert_serial_hex != nullptr ? mat.cert_serial_hex : "");
                        Serial.print(F(" dev_der="));
                        Serial.print(static_cast<unsigned long>(mat.device_cert_der_len));
                        Serial.print(F(" inter_der="));
                        Serial.println(static_cast<unsigned long>(mat.intermediate_cert_der_len));
                    }
                } else if (strncmp(serial_cmd_buf_, "PKI_SIGN ", 9) == 0) {
                    const char* nonce = serial_cmd_buf_ + 9;
                    std::unique_ptr<char[]> json_buf(
                        new (std::nothrow) char[pki_attestation::X509AttestationSigner::kRecommendedJsonBufSize]);
                    bool self_ok = false;
                    if (!json_buf) {
                        Serial.println(F("[pki] out of memory building attestation JSON"));
                    } else if (pki_signer_.buildAttestationJson(
                                   nonce,
                                   json_buf.get(),
                                   pki_attestation::X509AttestationSigner::kRecommendedJsonBufSize,
                                   &self_ok)) {
                        Serial.print(F("[pki] self_verify="));
                        Serial.println(self_ok ? F("PASS") : F("FAIL"));
                        Serial.println(json_buf.get());
                    } else {
                        Serial.print(F("[pki] sign failed, mbedtls_err="));
                        Serial.println(pki_signer_.lastMbedtlsError());
                    }
                } else if (strcmp(serial_cmd_buf_, "TB_SHOW_CONFIG") == 0) {
                    logCurrentConfig();
                } else if (strncmp(serial_cmd_buf_, "TB_SET_CONFIG ", 14) == 0) {
                    const char* json = serial_cmd_buf_ + 14;
                    if (!applyRuntimeConfigJson(json, strlen(json))) {
                        Serial.println(F("[tb_cfg] invalid JSON config; expected {\"access_token\":\"...\",...}"));
                    }
                }
                serial_cmd_len_ = 0U;
            }
            continue;
        }
        if (serial_cmd_len_ + 1U < sizeof(serial_cmd_buf_)) {
            serial_cmd_buf_[serial_cmd_len_++] = static_cast<char>(ch);
        } else {
            serial_cmd_len_ = 0U;
        }
    }
}

bool ThingsBoardClient::isUtcTimeSynced() const {
    return static_cast<int64_t>(time(nullptr)) >= thingsboard_config::kMinValidEpochSec;
}

int64_t ThingsBoardClient::currentEpochMs(uint32_t now_ms) const {
    const int64_t epoch_sec = static_cast<int64_t>(time(nullptr));
    if (epoch_sec < thingsboard_config::kMinValidEpochSec) {
        return 0LL;
    }
    return (epoch_sec * 1000LL) + static_cast<int64_t>(now_ms % 1000UL);
}

void ThingsBoardClient::onMqttMessage(const char* topic, const uint8_t* payload, unsigned int length) {
    if (topic == nullptr || payload == nullptr || length == 0) {
        return;
    }

    if (strcmp(topic, thingsboard_config::kTopicProvisionResponse) == 0) {
        provision_mgr_.handleProvisionResponse(payload, length, last_tick_ms_, nvs_store_);
        return;
    }

    const size_t prefix_len = strlen(thingsboard_config::kTopicRpcRequestPrefix);
    if (strncmp(topic, thingsboard_config::kTopicRpcRequestPrefix, prefix_len) == 0) {
        const char* request_id = topic + prefix_len;
        handleRpcRequest(request_id, payload, length);
        return;
    }

    const size_t attr_resp_prefix_len = strlen(thingsboard_config::kTopicAttributesResponsePrefix);
    if (strcmp(topic, thingsboard_config::kTopicAttributes) == 0 ||
        strncmp(topic, thingsboard_config::kTopicAttributesResponsePrefix, attr_resp_prefix_len) == 0) {
        handleAttributesMessage(payload, length);
    }
}

void ThingsBoardClient::handleAttributesMessage(const uint8_t* payload, unsigned int length) {
    JsonDocument doc;
    const DeserializationError error = deserializeJson(doc, payload, length);
    if (error) {
        Serial.print(F("[tb_cfg] attributes json parse error: "));
        Serial.println(error.c_str());
        return;
    }

    JsonObjectConst attr_obj = doc["shared"].is<JsonObjectConst>()
                                   ? doc["shared"].as<JsonObjectConst>()
                                   : doc.as<JsonObjectConst>();
    if (attr_obj.isNull()) {
        return;
    }

    ota_core::OtaMetadata ota_meta{};
    if (ota_esp32::extractOtaMetadata(attr_obj, &ota_meta)) {
        evaluateOtaMetadata(ota_meta);
    }
}

void ThingsBoardClient::evaluateOtaMetadata(const ota_core::OtaMetadata& ota_meta) {
    ota_core::OtaPolicyConfig policy_cfg{};
    policy_cfg.expected_fw_title = node_profile::kFirmwareTitle;
    policy_cfg.current_fw_version = node_profile::kFirmwareVersion;
    policy_cfg.max_sketch_bytes = static_cast<uint32_t>(ESP.getFreeSketchSpace());
    policy_cfg.require_tls_for_external_url = resolved_endpoint_.use_tls;

    const bool device_safe = (security_ptr_ != nullptr) ? !security_ptr_->state().alarm_on : true;
    const ota_core::OtaEvaluateResult eval =
        ota_tracker_.evaluateUpdate(ota_meta, policy_cfg, device_safe);

    if (eval.shouldExecute()) {
        pending_ota_meta_ = ota_meta;
        pending_ota_exec_ = true;
        has_deferred_ota_ = false;
        Serial.print(F("[ota] update queued title="));
        Serial.print(ota_meta.fw_title);
        Serial.print(F(" version="));
        Serial.print(ota_meta.fw_version);
        Serial.print(F(" size="));
        Serial.println(ota_meta.fw_size);
    } else if (eval.decision == ota_core::OtaDecision::DEFER_UNSAFE_DEVICE_STATE) {
        deferred_ota_meta_ = ota_meta;
        has_deferred_ota_ = true;
        Serial.println(F("[ota] update deferred while security alarm is active"));
        publishOtaStatus(ota_core::OtaState::FAILED, eval.reason);
    } else if (eval.shouldReportFailure()) {
        has_deferred_ota_ = false;
        Serial.print(F("[ota] update rejected reason="));
        Serial.println(eval.reason);
        ota_tracker_.markFailed(ota_meta);
        publishOtaStatus(ota_core::OtaState::FAILED, eval.reason);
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

    // Optional CommandGuard + UtcParser check when command envelope fields are present.
    bool has_guard_envelope = false;
    JsonObjectConst env_obj;
    if (params.is<JsonObjectConst>()) {
        JsonObjectConst p_obj = params.as<JsonObjectConst>();
        if (!p_obj["command_id"].isNull() || !p_obj["expires_at"].isNull() ||
            !p_obj["issued_at"].isNull()) {
            has_guard_envelope = true;
            env_obj = p_obj;
        }
    }
    if (!has_guard_envelope &&
        (!doc["command_id"].isNull() || !doc["expires_at"].isNull() ||
         !doc["issued_at"].isNull())) {
        has_guard_envelope = true;
        env_obj = doc.as<JsonObjectConst>();
    }

    const char* guarded_command_id = nullptr;
    if (has_guard_envelope) {
        node_sec::CommandEnvelope env{};
        env.schema_version = env_obj["schema_version"].is<int32_t>()
                                 ? env_obj["schema_version"].as<int32_t>()
                                 : node_sec::CommandGuard::kExpectedSchemaVersion;
        env.device_id = env_obj["device_id"].is<const char*>()
                            ? env_obj["device_id"].as<const char*>()
                            : command_guard_.expectedDeviceId();
        env.command_id = env_obj["command_id"].is<const char*>()
                             ? env_obj["command_id"].as<const char*>()
                             : nullptr;
        guarded_command_id = env.command_id;

        bool invalid_issued_at = false;
        if (!env_obj["issued_at"].isNull()) {
            if (env_obj["issued_at"].is<const char*>() &&
                node_sec::UtcParser::tryParseIso8601UtcMs(
                    env_obj["issued_at"].as<const char*>(), &env.issued_at_epoch_ms)) {
                env.has_issued_at = true;
            } else {
                invalid_issued_at = true;
            }
        }

        if (env_obj["expires_at"].is<const char*>()) {
            env.has_expires_at = node_sec::UtcParser::tryParseIso8601UtcMs(
                env_obj["expires_at"].as<const char*>(), &env.expires_at_epoch_ms);
        }

        if (!env_obj["ttl_ms"].isNull()) {
            env.has_ttl_ms = true;
            env.ttl_ms = env_obj["ttl_ms"].is<int64_t>() ? env_obj["ttl_ms"].as<int64_t>() : -1LL;
        }
        env.require_time_sync = env_obj["require_time_sync"].is<bool>()
                                    ? env_obj["require_time_sync"].as<bool>()
                                    : true;

        node_sec::ClockContext clock{};
        clock.time_synced = isUtcTimeSynced();
        clock.now_utc_epoch_ms = currentEpochMs(last_tick_ms_);
        clock.now_uptime_ms = last_tick_ms_;
        clock.session_online = mqtt_transport_.isConnected();

        const node_sec::AdmissionResult guard_res =
            invalid_issued_at
                ? node_sec::AdmissionResult{node_sec::CommandGuardDecision::REJECT,
                                            node_sec::CommandAckStatus::REJECTED,
                                            node_sec::CommandGuardReason::INVALID_EXPIRY}
                : command_guard_.validate(env, clock);

        if (guard_res.decision != node_sec::CommandGuardDecision::ADMIT) {
            const char* ack_status = node_sec::CommandGuard::ackStatusToString(guard_res.ack_status);
            const char* reject_reason = node_sec::CommandGuard::reasonToString(guard_res.reason);
            Serial.print(F("[tb_rpc] guard rejected: status="));
            Serial.print(ack_status);
            Serial.print(F(" reason="));
            Serial.println(reject_reason);

            char resp_topic[64];
            snprintf(resp_topic, sizeof(resp_topic), "%s%s",
                     thingsboard_config::kTopicRpcResponsePrefix, request_id);

            const node_sec::SecurityState& current_state = security_ptr_->state();
            JsonDocument resp_doc;
            resp_doc["success"] = false;
            resp_doc["method"] = method;
            if (guarded_command_id != nullptr) {
                resp_doc["command_id"] = guarded_command_id;
            }
            resp_doc["status"] = ack_status;
            resp_doc["reason"] = reject_reason;
            resp_doc["security_mode"] = node_sec::SecurityController::modeToString(current_state.mode);
            resp_doc["motion_detected"] = current_state.motion_detected;
            resp_doc["alarm_on"] = current_state.alarm_on;
            resp_doc["servo_angle"] = current_state.servo_angle;

            char resp_buf[320];
            serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
            mqtt_transport_.publishStr(resp_topic, resp_buf, 1, false);
            return;
        }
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
    } else if (strcmp(method, "dispatch_command") == 0 ||
               strcmp(method, "dispatchCommand") == 0) {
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
        if (has_guard_envelope && guarded_command_id != nullptr) {
            command_guard_.recordProcessed(guarded_command_id);
        }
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
    if (guarded_command_id != nullptr) {
        resp_doc["command_id"] = guarded_command_id;
    }
    resp_doc["status"] = applied ? "applied" : "rejected";
    resp_doc["reason"] = node_sec::SecurityController::rejectReasonToString(res.reason);
    resp_doc["security_mode"] = node_sec::SecurityController::modeToString(current_state.mode);
    resp_doc["motion_detected"] = current_state.motion_detected;
    resp_doc["alarm_on"] = current_state.alarm_on;
    resp_doc["servo_angle"] = current_state.servo_angle;

    char resp_buf[320];
    serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
    mqtt_transport_.publishStr(resp_topic, resp_buf, 1, false);

    Serial.print(F("[tb_rpc] response sent: "));
    Serial.println(resp_buf);
}

bool ThingsBoardClient::startMqttTransport() {
    if (!provision_mgr_.hasAccessToken() || mqtt_transport_.isStarted()) {
        return false;
    }

    const char* token = provision_mgr_.accessToken();
    Serial.print(F("[tb_mqtt] starting transport uri="));
    Serial.print(resolved_endpoint_.uri);
    Serial.print(F(" tls="));
    Serial.print(resolved_endpoint_.use_tls ? F("true") : F("false"));
    Serial.print(F(" token="));
    Serial.print(token[0]);
    Serial.println(F("*** ..."));

    tb_mqtt_esp32::TbMqttClientConfig cfg{};
    cfg.endpoint = resolved_endpoint_;
    cfg.client_id = client_id_;
    cfg.username = token;
    cfg.password = nullptr;
    cfg.use_builtin_ca_bundle = thingsboard_config::kUseBuiltinCaBundle;
    cfg.root_ca_pem = thingsboard_config::kRootCaPem;
    cfg.ws_subprotocol = thingsboard_config::kWsSubprotocol;
    cfg.keepalive_sec = thingsboard_config::kKeepAliveSec;
    cfg.reconnect_timeout_ms = thingsboard_config::kReconnectIntervalMs;
    if (!mqtt_transport_.start(cfg)) {
        Serial.println(F("[tb_mqtt] failed to start esp_mqtt_client"));
        return false;
    }
    return true;
}

void ThingsBoardClient::onMqttConnected(const node_sec::SecurityState& state) {
    Serial.println(F("[tb_mqtt] connected successfully!"));
    ++stats_.connect_count;
    was_connected_ = true;
    force_telemetry_ = true;
    backfill_pacer_.reset();

    mqtt_transport_.subscribe(thingsboard_config::kTopicRpcRequestPattern, 1);
    mqtt_transport_.subscribe(thingsboard_config::kTopicAttributes, 1);
    mqtt_transport_.subscribe(thingsboard_config::kTopicAttributesResponsePattern, 1);
    sendClientAttributes(state);
    requestSharedAttributes();
}

void ThingsBoardClient::processMqttEvents(const node_sec::SecurityState& state) {
    tb_mqtt_esp32::TbMqttEvent ev{};
    for (uint8_t i = 0U; i < 8U && mqtt_transport_.pollEvent(&ev); ++i) {
        switch (ev.type) {
            case tb_mqtt_esp32::TbMqttEvent::Type::CONNECTED:
                onMqttConnected(state);
                break;
            case tb_mqtt_esp32::TbMqttEvent::Type::DISCONNECTED:
                if (was_connected_) {
                    Serial.println(F("[tb_mqtt] connection lost"));
                    ++stats_.disconnect_count;
                    was_connected_ = false;
                }
                break;
            case tb_mqtt_esp32::TbMqttEvent::Type::ERROR:
                Serial.print(F("[tb_mqtt] error type="));
                Serial.print(ev.error_type);
                Serial.print(F(" code="));
                Serial.print(ev.err_code);
                Serial.print(F(" extra="));
                Serial.println(ev.err_extra);
                if (ev.error_type == MQTT_ERROR_TYPE_CONNECTION_REFUSED &&
                    (ev.err_code == 4 || ev.err_code == 5)) {
                    Serial.println(
                        F("[tb_mqtt] auth rejected (rc=4/5); verify device token or send TB_RESET_AUTH"));
                }
                break;
            case tb_mqtt_esp32::TbMqttEvent::Type::DATA:
                onMqttMessage(ev.topic, ev.payload, ev.payload_len);
                break;
        }
    }
}

void ThingsBoardClient::sendClientAttributes(const node_sec::SecurityState& state) {
    JsonDocument attr_doc;
    attr_doc["node_id"] = node_profile::kNodeId;
    attr_doc["role"] = node_profile::kNodeRole;
    attr_doc["env"] = node_profile::kBuildEnvName;
    attr_doc["motion_sensor"] = node_profile::kExpectedMotionSensor;
    attr_doc["buzzer"] = node_profile::kExpectedBuzzer;
    attr_doc["servo"] = node_profile::kExpectedServo;
    attr_doc["firmware_version"] = node_profile::kFirmwareVersion;
    attr_doc["current_fw_title"] = node_profile::kFirmwareTitle;
    attr_doc["current_fw_version"] = node_profile::kFirmwareVersion;
    attr_doc["mqtt_transport"] = "thingsboard_v1";
    attr_doc["mqtt_protocol"] = tb_mqtt_core::transportKindToString(resolved_endpoint_.transport);
    attr_doc["tb_device_name"] = provision_mgr_.deviceName();
    attr_doc["auth_source"] =
        tb_auth::ProvisioningManager::sourceToString(provision_mgr_.credentialSource());
    attr_doc["tls_enabled"] = resolved_endpoint_.use_tls;
    attr_doc["security_mode"] = node_sec::SecurityController::modeToString(state.mode);
    attr_doc["motion_detected"] = state.motion_detected;
    attr_doc["alarm_on"] = state.alarm_on;
    attr_doc["servo_angle"] = state.servo_angle;

    char attr_buf[512];
    serializeJson(attr_doc, attr_buf, sizeof(attr_buf));
    mqtt_transport_.publishStr(thingsboard_config::kTopicAttributes, attr_buf, 1, false);

    Serial.print(F("[tb_mqtt] client attributes sent: "));
    Serial.println(attr_buf);
}

void ThingsBoardClient::requestSharedAttributes() {
    char req_topic[64];
    snprintf(req_topic, sizeof(req_topic), "%s1", thingsboard_config::kTopicAttributesRequestPrefix);
    if (mqtt_transport_.publishStr(req_topic, thingsboard_config::kSharedAttrRequestPayload, 1, false)) {
        Serial.println(F("[tb_cfg] requested shared OTA attributes from ThingsBoard"));
    }
}

void ThingsBoardClient::publishOtaStatus(ota_core::OtaState state, const char* fw_error) {
    if (!mqtt_transport_.isConnected()) {
        return;
    }
    JsonDocument doc;
    doc["current_fw_title"] = node_profile::kFirmwareTitle;
    doc["current_fw_version"] = node_profile::kFirmwareVersion;
    doc["fw_state"] = ota_core::otaStateToString(state);
    if (fw_error != nullptr && fw_error[0] != '\0') {
        doc["fw_error"] = fw_error;
    }

    char buf[256];
    serializeJson(doc, buf, sizeof(buf));
    mqtt_transport_.publishStr(thingsboard_config::kTopicTelemetry, buf, 1, false);
    Serial.print(F("[ota] status published: "));
    Serial.println(buf);
}

void ThingsBoardClient::executePendingOta() {
    pending_ota_exec_ = false;

    if (security_ptr_ != nullptr && security_ptr_->state().alarm_on) {
        deferred_ota_meta_ = pending_ota_meta_;
        has_deferred_ota_ = true;
        publishOtaStatus(ota_core::OtaState::FAILED, "deferred_alarm_active");
        return;
    }

    bool preserve_away = false;
    if (security_ptr_ != nullptr) {
        preserve_away = (security_ptr_->state().mode == node_sec::SecurityMode::AWAY);
        security_ptr_->setServoAngle(node_profile::kServoInitialAngleDeg);
        if (safe_sync_cb_ != nullptr) {
            safe_sync_cb_(safe_sync_ctx_);
        }
    }

    publishOtaStatus(ota_core::OtaState::DOWNLOADING);
    delay(150);
    ota_esp32::EspOtaWatchdog::feed();

    // Free the WSS/TLS esp_mqtt_client session (~45KB+ heap) before opening HTTPS OTA download.
    mqtt_transport_.stopAndDestroy();
    was_connected_ = false;

    const bool host_overridden = (strcmp(resolved_endpoint_.host, thingsboard_config::kServer) != 0);
    char derived_host[tb_auth::RuntimeNetworkConfig::kMaxMqttHostLen + 1]{};
    if (thingsboard_config::kHttpServer[0] != '\0' && !host_overridden) {
        strncpy(derived_host, thingsboard_config::kHttpServer, sizeof(derived_host) - 1U);
        derived_host[sizeof(derived_host) - 1U] = '\0';
    } else {
        ota_core::deriveHttpHostFromMqttHost(
            resolved_endpoint_.host, derived_host, sizeof(derived_host));
    }

    const bool is_tb_cloud = (strcmp(derived_host, "thingsboard.cloud") == 0);
    const uint16_t default_http_port =
        host_overridden ? (resolved_endpoint_.use_tls ? 443U : 8080U) : thingsboard_config::kHttpPort;
    ota_esp32::DownloadConfig dl_cfg{};
    dl_cfg.http_host = derived_host;
    dl_cfg.http_port = is_tb_cloud ? 443U : default_http_port;
    dl_cfg.use_tls = is_tb_cloud ? true : ((dl_cfg.http_port == 443U) || resolved_endpoint_.use_tls);
    if (pending_ota_meta_.has_fw_url && pending_ota_meta_.fw_url[0] != '\0') {
        dl_cfg.use_tls = (strncmp(pending_ota_meta_.fw_url, "https://", 8) == 0);
    }
    dl_cfg.use_builtin_ca_bundle = thingsboard_config::kUseBuiltinCaBundle;
    dl_cfg.root_ca_pem = thingsboard_config::kHttpsRootCaPem;
    dl_cfg.access_token = provision_mgr_.accessToken();
    dl_cfg.current_fw_version = node_profile::kFirmwareVersion;
    dl_cfg.preserve_sec_away = preserve_away;

    Serial.print(F("[ota] starting HTTPS stream host="));
    Serial.print(dl_cfg.http_host);
    Serial.print(F(":"));
    Serial.print(dl_cfg.http_port);
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());

    const ota_esp32::DownloadResult dl_res =
        ota_esp32::EspOtaDownloader::downloadAndFlash(pending_ota_meta_, dl_cfg);
    if (dl_res.success) {
        Serial.print(F("[ota] flash verified bytes="));
        Serial.print(dl_res.bytes_written);
        Serial.print(F(" elapsed_ms="));
        Serial.println(dl_res.elapsed_ms);
        if (safe_sync_cb_ != nullptr) {
            safe_sync_cb_(safe_sync_ctx_);
        }
        Serial.println(F("[ota] rebooting into updated partition..."));
        Serial.flush();
        ESP.restart();
    }

    Serial.print(F("[ota] download/flash failed reason="));
    Serial.println(dl_res.error_reason);
    ota_tracker_.markFailed(pending_ota_meta_);
    strncpy(last_ota_error_, dl_res.error_reason, sizeof(last_ota_error_) - 1U);
    last_ota_error_[sizeof(last_ota_error_) - 1U] = '\0';
    pending_ota_fail_report_ = true;
}

bool ThingsBoardClient::sendTelemetry(uint32_t now_ms,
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
    if (!mqtt_transport_.publishStr(thingsboard_config::kTopicTelemetry, buf, 1, false)) {
        Serial.println(F("[tb_mqtt] live security telemetry publish failed; buffering"));
        return false;
    }

    last_telemetry_ms_ = now_ms;
    ++stats_.telemetry_sent_count;

    Serial.print(F("[tb_mqtt] telemetry published: "));
    Serial.println(buf);
    return true;
}

void ThingsBoardClient::enqueueOfflineEvent(uint32_t now_ms,
                                            const node_sec::SecurityState& state,
                                            const char* event_type,
                                            const char* trigger_source) {
    node_sec::QueuedSecurityEvent item{};
    item.mode = static_cast<uint8_t>(state.mode);
    item.motion_detected = state.motion_detected;
    item.alarm_on = state.alarm_on;
    item.servo_angle = state.servo_angle;
    item.uptime_ms = now_ms;
    item.ts_ms = currentEpochMs(now_ms);
    item.has_ts = (item.ts_ms > 0LL);

    if (event_type != nullptr && event_type[0] != '\0') {
        snprintf(item.event_type, sizeof(item.event_type), "%s", event_type);
    }
    if (trigger_source != nullptr && trigger_source[0] != '\0') {
        snprintf(item.trigger_source, sizeof(item.trigger_source), "%s", trigger_source);
    }

    const bool is_high_priority =
        (event_type != nullptr &&
         (strcmp(event_type, "alarm_triggered") == 0 ||
          strcmp(event_type, "alarm_cleared") == 0 ||
          strcmp(event_type, "security_mode_changed") == 0 ||
          strcmp(event_type, "servo_moved") == 0));
    const node_sec::SecurityEventPriority prio =
        is_high_priority ? node_sec::kPriorityHigh
                         : node_sec::kPriorityLow;

    const auto res = offline_queue_.push(item, prio);
    if (res.stored) {
        ++stats_.offline_enqueued_count;
    }
    Serial.print(F("[tb_offline] security event prio="));
    Serial.print(node_sec::securityEventPriorityToString(prio));
    Serial.print(F(" status="));
    Serial.print(node_sec::securityQueuePushStatusToString(res.status));
    Serial.print(F(" size="));
    Serial.print(static_cast<unsigned long>(res.size_after));
    Serial.print(F("/"));
    Serial.println(static_cast<unsigned long>(offline_queue_.capacity()));
}

void ThingsBoardClient::drainOneOfflineEvent(uint32_t now_ms) {
    node_sec::QueuedSecurityEvent item{};
    if (!offline_queue_.peek(&item)) {
        return;
    }

    JsonDocument doc;
    JsonObject values = item.has_ts ? doc[0]["values"].to<JsonObject>() : doc.to<JsonObject>();
    if (item.has_ts) {
        doc[0]["ts"] = item.ts_ms;
    }
    values["security_mode"] =
        node_sec::SecurityController::modeToString(static_cast<node_sec::SecurityMode>(item.mode));
    values["motion_detected"] = item.motion_detected;
    values["alarm_on"] = item.alarm_on;
    values["servo_angle"] = item.servo_angle;
    values["uptime_ms"] = item.uptime_ms;
    if (item.event_type[0] != '\0') {
        values["event_type"] = item.event_type;
    }
    if (item.trigger_source[0] != '\0') {
        values["trigger_source"] = item.trigger_source;
    }
    values["buffered"] = true;

    char buf[448];
    const size_t len = serializeJson(doc, buf, sizeof(buf));
    if (len > 0U && mqtt_transport_.publish(thingsboard_config::kTopicTelemetry, buf, len, 1, false)) {
        offline_queue_.pop();
        backfill_pacer_.onSuccess(now_ms);
        ++stats_.backfill_sent_count;
        Serial.print(F("[tb_backfill] drained 1 security event, remaining="));
        Serial.println(static_cast<unsigned long>(offline_queue_.size()));
    } else {
        backfill_pacer_.onFailure(now_ms);
        Serial.print(F("[tb_backfill] publish failed; backoff_ms="));
        Serial.println(static_cast<unsigned long>(backfill_pacer_.currentBackoffMs()));
    }
}

void ThingsBoardClient::tick(uint32_t now_ms,
                             bool wifi_connected,
                             node_sec::SecurityController& security,
                             bool state_changed,
                             const char* event_type,
                             const char* trigger_source) {
    last_tick_ms_ = now_ms;
    security_ptr_ = &security;
    pollSerialAuthCommands();

    const bool ready_operational = (provision_mgr_.phase() == tb_auth::AuthPhase::READY_OPERATIONAL);
    const bool interval_elapsed =
        (static_cast<uint32_t>(now_ms - last_telemetry_ms_) >=
         thingsboard_config::kTelemetryIntervalMs);
    const bool should_emit =
        ready_operational && (force_telemetry_ || interval_elapsed || state_changed || rpc_state_dirty_);
    const char* effective_event = (event_type != nullptr) ? event_type : rpc_event_type_;
    const char* effective_source = (trigger_source != nullptr) ? trigger_source : rpc_trigger_source_;

    auto clearPendingFlags = [&]() {
        last_telemetry_ms_ = now_ms;
        force_telemetry_ = false;
        rpc_state_dirty_ = false;
        rpc_event_type_ = nullptr;
        rpc_trigger_source_ = nullptr;
    };

    if (!wifi_connected) {
        if (mqtt_transport_.isStarted()) {
            mqtt_transport_.stopAndDestroy();
        }
        if (was_connected_) {
            Serial.println(F("[tb_mqtt] wifi disconnected, dropping mqtt state"));
            ++stats_.disconnect_count;
            was_connected_ = false;
        }
        provision_mgr_.onNetworkDisconnected(now_ms);
        if (should_emit) {
            enqueueOfflineEvent(now_ms, security.state(), effective_event, effective_source);
            clearPendingFlags();
        }
        return;
    }

    if (!sntp_started_) {
        configTime(0, 0, "pool.ntp.org", "time.nist.gov", "time.google.com");
        sntp_started_ = true;
        sntp_start_ms_ = now_ms;
    }
    if (isUtcTimeSynced()) {
        if (!sntp_synced_logged_) {
            Serial.println(F("[tb_sntp] UTC clock synchronized"));
            sntp_synced_logged_ = true;
        }
    } else if (resolved_endpoint_.use_tls) {
        if (!sntp_wait_logged_) {
            Serial.println(F("[tb_sntp] waiting up to 5s for UTC sync before TLS..."));
            sntp_wait_logged_ = true;
        }
        if (static_cast<uint32_t>(now_ms - sntp_start_ms_) <
            thingsboard_config::kSntpWaitTimeoutMs) {
            if (should_emit) {
                enqueueOfflineEvent(now_ms, security.state(), effective_event, effective_source);
                clearPendingFlags();
            }
            return;
        }
        if (!sntp_timeout_logged_) {
            Serial.println(F("[tb_sntp] sync timeout, attempting TLS handshake anyway"));
            sntp_timeout_logged_ = true;
        }
    }

    if (!ready_operational) {
        if (mqtt_transport_.isStarted()) {
            mqtt_transport_.stopAndDestroy();
        }
        return;
    }

    if (!mqtt_transport_.isStarted()) {
        startMqttTransport();
    }

    processMqttEvents(security.state());

    if (!mqtt_transport_.isConnected()) {
        if (should_emit) {
            enqueueOfflineEvent(now_ms, security.state(), effective_event, effective_source);
            clearPendingFlags();
        }
        return;
    }

    if (boot_guard_ptr_ != nullptr) {
        if (boot_guard_ptr_->confirmSelfTestPassed()) {
            publishOtaStatus(ota_core::OtaState::UPDATED);
        } else if (boot_guard_ptr_->hasPendingRollbackReport()) {
            publishOtaStatus(ota_core::OtaState::FAILED, "boot_self_test_rollback");
            boot_guard_ptr_->clearRollbackReport();
        }
    }
    if (pending_ota_fail_report_) {
        pending_ota_fail_report_ = false;
        publishOtaStatus(ota_core::OtaState::FAILED, last_ota_error_);
    }
    if (has_deferred_ota_ && !security.state().alarm_on) {
        has_deferred_ota_ = false;
        evaluateOtaMetadata(deferred_ota_meta_);
    }
    if (pending_ota_exec_) {
        executePendingOta();
        return;
    }

    if (should_emit) {
        if (!sendTelemetry(now_ms, security.state(), effective_event, effective_source)) {
            enqueueOfflineEvent(now_ms, security.state(), effective_event, effective_source);
        }
        if (state_changed || rpc_state_dirty_) {
            sendClientAttributes(security.state());
        }
        clearPendingFlags();
    } else if (!offline_queue_.empty() && backfill_pacer_.canAttemptDrain(now_ms)) {
        drainOneOfflineEvent(now_ms);
    }
}

}  // namespace node_sec_arduino
