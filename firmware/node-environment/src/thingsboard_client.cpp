#include "thingsboard_client.h"

#include <ArduinoJson.h>
#include <memory>
#include <new>
#include <stdio.h>
#include <string.h>
#include <time.h>

#include "node_profile.h"

namespace node_env {

namespace {

void extractFloatField(JsonObjectConst obj, const char* key, bool* has_field, float* out_value) {
    JsonVariantConst val = obj[key];
    if (val.is<float>() || val.is<double>() || val.is<int>()) {
        *has_field = true;
        *out_value = val.as<float>();
    }
}

ThresholdsPatch extractThresholdsPatch(JsonObjectConst obj) {
    ThresholdsPatch patch;
    extractFloatField(obj, "light_on_lux", &patch.has_light_on_lux, &patch.light_on_lux);
    extractFloatField(obj, "light_off_lux", &patch.has_light_off_lux, &patch.light_off_lux);
    extractFloatField(obj, "fan_on_temp_c", &patch.has_fan_on_temp_c, &patch.fan_on_temp_c);
    extractFloatField(obj, "fan_off_temp_c", &patch.has_fan_off_temp_c, &patch.fan_off_temp_c);
    return patch;
}

}  // namespace

ThingsBoardClient* ThingsBoardClient::instance_ = nullptr;

ThingsBoardClient::ThingsBoardClient()
    : plain_wifi_client_(),
      tls_wifi_client_(),
      mqtt_client_(plain_wifi_client_) {
    instance_ = this;
}

void ThingsBoardClient::configureMqttTransport(const tb_auth::RuntimeNetworkConfig* runtime_cfg) {
    const char* raw_host =
        (runtime_cfg != nullptr && runtime_cfg->hasMqttHost()) ? runtime_cfg->mqtt_host
                                                               : thingsboard_config::kServer;
    strncpy(effective_mqtt_host_, raw_host, sizeof(effective_mqtt_host_) - 1U);
    effective_mqtt_host_[sizeof(effective_mqtt_host_) - 1U] = '\0';

    effective_mqtt_port_ = (runtime_cfg != nullptr && runtime_cfg->mqtt_port > 0U)
                               ? runtime_cfg->mqtt_port
                               : thingsboard_config::kPort;

    if (effective_mqtt_port_ == 1883U) {
        effective_use_tls_ = false;
    } else if (effective_mqtt_port_ == 8883U) {
        effective_use_tls_ = true;
    } else {
        effective_use_tls_ = thingsboard_config::kUseTls;
    }

    if (mqtt_client_.connected()) {
        mqtt_client_.disconnect();
    }
    was_connected_ = false;

    if (effective_use_tls_) {
        tls_wifi_client_.setCACert(thingsboard_config::kRootCaPem);
        mqtt_client_.setClient(tls_wifi_client_);
    } else {
        mqtt_client_.setClient(plain_wifi_client_);
    }
    mqtt_client_.setServer(effective_mqtt_host_, effective_mqtt_port_);
}

void ThingsBoardClient::begin() {
    const uint64_t mac = ESP.getEfuseMac();
    const uint16_t mac_suffix = static_cast<uint16_t>((mac >> 32) ^ (mac & 0xFFFFULL));
    snprintf(client_id_, sizeof(client_id_), "%s-%s-%04x",
             node_profile::kNodeId, node_profile::kBuildEnvName, mac_suffix);

    tb_auth::RuntimeNetworkConfig runtime_cfg{};
    nvs_store_.loadRuntimeConfig(&runtime_cfg);
    configureMqttTransport(&runtime_cfg);

    mqtt_client_.setCallback(ThingsBoardClient::onMqttMessageStatic);
    mqtt_client_.setBufferSize(768);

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
    Serial.print(effective_use_tls_ ? F("true") : F("false"));
    Serial.print(F(" server="));
    Serial.print(effective_mqtt_host_);
    Serial.print(F(":"));
    Serial.print(effective_mqtt_port_);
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

bool ThingsBoardClient::loadPersistedThresholds(AutomationController& automation) {
    automation_ptr_ = &automation;
    AutomationThresholds saved;
    if (!threshold_store_.load(&saved)) {
        Serial.println(F("[tb_cfg] no saved thresholds in NVS; using defaults"));
        return false;
    }
    const CommandResult res = automation.setThresholds(saved);
    if (res.status == CommandStatus::APPLIED) {
        Serial.print(F("[tb_cfg] loaded NVS thresholds: light_on="));
        Serial.print(saved.light_on_lux, 1);
        Serial.print(F(" light_off="));
        Serial.print(saved.light_off_lux, 1);
        Serial.print(F(" fan_on="));
        Serial.print(saved.fan_on_temp_c, 1);
        Serial.print(F(" fan_off="));
        Serial.println(saved.fan_off_temp_c, 1);
        return true;
    }
    return false;
}

bool ThingsBoardClient::isConnected() {
    return (provision_mgr_.phase() == tb_auth::AuthPhase::READY_OPERATIONAL) &&
           mqtt_client_.connected();
}

void ThingsBoardClient::resetProvisionedCredentials() {
    mqtt_client_.disconnect();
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
    last_reconnect_attempt_ms_ = 0UL;

    if (parsed.hasWifiSsid()) {
        pending_runtime_cfg_ = parsed;
        pending_wifi_reconfig_ = true;
    }

    Serial.print(F("[tb_cfg] runtime config applied: nvs_net_saved="));
    Serial.print(net_saved ? F("true") : F("false"));
    Serial.print(F(" server="));
    Serial.print(effective_mqtt_host_);
    Serial.print(F(":"));
    Serial.print(effective_mqtt_port_);
    Serial.print(F(" tls="));
    Serial.print(effective_use_tls_ ? F("true") : F("false"));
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
    Serial.print(F(" server="));
    Serial.print(effective_mqtt_host_);
    Serial.print(F(":"));
    Serial.print(effective_mqtt_port_);
    Serial.print(F(" tls="));
    Serial.print(effective_use_tls_ ? F("true") : F("false"));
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
            serial_cmd_len_ = 0U;  // Discard oversized line cleanly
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

void ThingsBoardClient::logTlsErrorIfAvailable() {
    if (!effective_use_tls_) {
        return;
    }
    char tls_err[64]{};
    const int err_code = tls_wifi_client_.lastError(tls_err, sizeof(tls_err));
    if (err_code != 0) {
        Serial.print(F("[tb_tls] lastError="));
        Serial.print(err_code);
        Serial.print(F(" msg="));
        Serial.println(tls_err);
    }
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

    if (strcmp(topic, thingsboard_config::kTopicProvisionResponse) == 0) {
        provision_mgr_.handleProvisionResponse(payload, length, last_tick_ms_, nvs_store_);
        return;
    }

    const size_t rpc_prefix_len = strlen(thingsboard_config::kTopicRpcRequestPrefix);
    if (strncmp(topic, thingsboard_config::kTopicRpcRequestPrefix, rpc_prefix_len) == 0) {
        const char* request_id = topic + rpc_prefix_len;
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
    DeserializationError error = deserializeJson(doc, payload, length);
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

    const ThresholdsPatch patch = extractThresholdsPatch(attr_obj);
    if (patch.any() && automation_ptr_ != nullptr) {
        const CommandResult res = automation_ptr_->applyThresholdsPatch(patch);
        if (res.status == CommandStatus::APPLIED) {
            const bool saved_ok = threshold_store_.save(res.state.thresholds);
            Serial.print(F("[tb_cfg] thresholds updated: light_on="));
            Serial.print(res.state.thresholds.light_on_lux, 1);
            Serial.print(F(" light_off="));
            Serial.print(res.state.thresholds.light_off_lux, 1);
            Serial.print(F(" fan_on="));
            Serial.print(res.state.thresholds.fan_on_temp_c, 1);
            Serial.print(F(" fan_off="));
            Serial.print(res.state.thresholds.fan_off_temp_c, 1);
            Serial.print(F(" nvs_saved="));
            Serial.println(saved_ok ? F("true") : F("false"));
            publishThresholdAttributes("applied");
        } else {
            Serial.print(F("[tb_cfg] thresholds rejected: reason="));
            Serial.println(AutomationController::rejectReasonToString(res.reason));
            publishThresholdAttributes("rejected_invalid_thresholds");
        }
    }

    ota_core::OtaMetadata ota_meta{};
    if (ota_esp32::extractOtaMetadata(attr_obj, &ota_meta)) {
        ota_core::OtaPolicyConfig policy_cfg{};
        policy_cfg.expected_fw_title = node_profile::kFirmwareTitle;
        policy_cfg.current_fw_version = node_profile::kFirmwareVersion;
        policy_cfg.max_sketch_bytes = static_cast<uint32_t>(ESP.getFreeSketchSpace());
        policy_cfg.require_tls_for_external_url = effective_use_tls_;

        const ota_core::OtaEvaluateResult eval =
            ota_tracker_.evaluateUpdate(ota_meta, policy_cfg, true);
        if (eval.shouldExecute()) {
            pending_ota_meta_ = ota_meta;
            pending_ota_exec_ = true;
            ota_sntp_wait_logged_ = false;
            Serial.print(F("[ota] update queued title="));
            Serial.print(ota_meta.fw_title);
            Serial.print(F(" version="));
            Serial.print(ota_meta.fw_version);
            Serial.print(F(" size="));
            Serial.println(ota_meta.fw_size);
        } else if (eval.shouldReportFailure()) {
            Serial.print(F("[ota] update rejected reason="));
            Serial.println(eval.reason);
            ota_tracker_.markFailed(ota_meta);
            publishOtaStatus(ota_core::OtaState::FAILED, eval.reason);
        }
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
    JsonVariantConst params = doc["params"];
    Serial.print(F("[tb_rpc] req_id="));
    Serial.print(request_id);
    Serial.print(F(" method="));
    Serial.println(method);

    if (automation_ptr_ == nullptr) {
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
        CommandEnvelope env{};
        env.schema_version = env_obj["schema_version"].is<int32_t>()
                                 ? env_obj["schema_version"].as<int32_t>()
                                 : CommandGuard::kExpectedSchemaVersion;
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
                UtcParser::tryParseIso8601UtcMs(env_obj["issued_at"].as<const char*>(),
                                                &env.issued_at_epoch_ms)) {
                env.has_issued_at = true;
            } else {
                invalid_issued_at = true;
            }
        }

        if (env_obj["expires_at"].is<const char*>()) {
            env.has_expires_at = UtcParser::tryParseIso8601UtcMs(
                env_obj["expires_at"].as<const char*>(), &env.expires_at_epoch_ms);
        }

        if (!env_obj["ttl_ms"].isNull()) {
            env.has_ttl_ms = true;
            env.ttl_ms = env_obj["ttl_ms"].is<int64_t>() ? env_obj["ttl_ms"].as<int64_t>() : -1LL;
        }
        env.require_time_sync = env_obj["require_time_sync"].is<bool>()
                                    ? env_obj["require_time_sync"].as<bool>()
                                    : true;

        ClockContext clock{};
        clock.time_synced = isUtcTimeSynced();
        clock.now_utc_epoch_ms = currentEpochMs(last_tick_ms_);
        clock.now_uptime_ms = last_tick_ms_;
        clock.session_online = mqtt_client_.connected();

        const AdmissionResult guard_res =
            invalid_issued_at
                ? AdmissionResult{CommandGuardDecision::REJECT, CommandAckStatus::REJECTED,
                                  CommandGuardReason::INVALID_EXPIRY}
                : command_guard_.validate(env, clock);

        if (guard_res.decision != CommandGuardDecision::ADMIT) {
            const char* ack_status = CommandGuard::ackStatusToString(guard_res.ack_status);
            const char* reject_reason = CommandGuard::reasonToString(guard_res.reason);
            Serial.print(F("[tb_rpc] guard rejected: status="));
            Serial.print(ack_status);
            Serial.print(F(" reason="));
            Serial.println(reject_reason);

            char resp_topic[64];
            snprintf(resp_topic, sizeof(resp_topic), "%s%s",
                     thingsboard_config::kTopicRpcResponsePrefix, request_id);

            const AutomationState& current_state = automation_ptr_->state();
            JsonDocument resp_doc;
            resp_doc["success"] = false;
            resp_doc["method"] = method;
            if (guarded_command_id != nullptr) {
                resp_doc["command_id"] = guarded_command_id;
            }
            resp_doc["status"] = ack_status;
            resp_doc["reason"] = reject_reason;
            resp_doc["mode"] = AutomationController::modeToString(current_state.mode);
            resp_doc["lamp_on"] = current_state.lamp_on;
            resp_doc["fan_on"] = current_state.fan_on;

            char resp_buf[320];
            serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
            mqtt_client_.publish(resp_topic, resp_buf);
            return;
        }
    }

    bool applied = false;
    const char* apply_reason = "none";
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
        apply_reason = AutomationController::rejectReasonToString(res.reason);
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
        apply_reason = AutomationController::rejectReasonToString(res.reason);
    } else if (strcmp(method, "setValue") == 0) {
        // Default ThingsBoard switch widget often invokes setValue with true/false.
        // Map to controlling lamp by default.
        bool target_state = doc["params"].as<bool>();
        CommandResult res = automation_ptr_->setLampManual(target_state);
        applied = (res.status == CommandStatus::APPLIED);
        apply_reason = AutomationController::rejectReasonToString(res.reason);
        Serial.println(F("[tb_rpc] setValue mapped to setLamp"));
    } else if (strcmp(method, "setMode") == 0) {
        const char* mode_str = doc["params"].is<const char*>()
                                   ? doc["params"].as<const char*>()
                                   : doc["params"]["mode"].as<const char*>();
        if (mode_str != nullptr) {
            CommandResult res = automation_ptr_->setModeFromString(mode_str);
            applied = (res.status == CommandStatus::APPLIED);
            apply_reason = AutomationController::rejectReasonToString(res.reason);
        } else {
            apply_reason = "invalid_mode";
        }
    } else if (strcmp(method, "setThresholds") == 0) {
        if (doc["params"].is<JsonObjectConst>()) {
            const ThresholdsPatch patch = extractThresholdsPatch(doc["params"].as<JsonObjectConst>());
            CommandResult res = automation_ptr_->applyThresholdsPatch(patch);
            applied = (res.status == CommandStatus::APPLIED);
            apply_reason = AutomationController::rejectReasonToString(res.reason);
            if (applied) {
                threshold_store_.save(res.state.thresholds);
                publishThresholdAttributes("applied");
            } else {
                publishThresholdAttributes("rejected_invalid_thresholds");
            }
        } else {
            apply_reason = "invalid_thresholds";
        }
    } else if (strcmp(method, "getState") == 0 || strcmp(method, "getTelemetry") == 0) {
        applied = true;
    } else {
        apply_reason = "unknown_method";
        Serial.print(F("[tb_rpc] unknown method: "));
        Serial.println(method);
    }

    if (applied) {
        ++stats_.rpc_applied_count;
        if (has_guard_envelope && guarded_command_id != nullptr) {
            command_guard_.recordProcessed(guarded_command_id);
        }
    }

    // Two-way RPC response
    char resp_topic[64];
    snprintf(resp_topic, sizeof(resp_topic), "%s%s",
             thingsboard_config::kTopicRpcResponsePrefix, request_id);

    const AutomationState& current_state = automation_ptr_->state();
    JsonDocument resp_doc;
    resp_doc["success"] = applied;
    resp_doc["method"] = method;
    if (guarded_command_id != nullptr) {
        resp_doc["command_id"] = guarded_command_id;
    }
    resp_doc["status"] = applied ? "applied" : "rejected";
    resp_doc["reason"] = apply_reason;
    resp_doc["mode"] = AutomationController::modeToString(current_state.mode);
    resp_doc["lamp_on"] = current_state.lamp_on;
    resp_doc["fan_on"] = current_state.fan_on;

    char resp_buf[320];
    serializeJson(resp_doc, resp_buf, sizeof(resp_buf));
    mqtt_client_.publish(resp_topic, resp_buf);

    Serial.print(F("[tb_rpc] response sent: "));
    Serial.println(resp_buf);
}

bool ThingsBoardClient::reconnect(uint32_t now_ms) {
    last_reconnect_attempt_ms_ = now_ms;
    if (!provision_mgr_.hasAccessToken()) {
        return false;
    }

    const char* token = provision_mgr_.accessToken();
    Serial.print(F("[tb_mqtt] connecting to "));
    Serial.print(effective_mqtt_host_);
    Serial.print(F(":"));
    Serial.print(effective_mqtt_port_);
    Serial.print(F(" tls="));
    Serial.print(effective_use_tls_ ? F("true") : F("false"));
    Serial.print(F(" token="));
    Serial.print(token[0]);
    Serial.println(F("*** ..."));

    // ThingsBoard MQTT uses Access Token as Username; password is empty/null.
    if (mqtt_client_.connect(client_id_, token, nullptr)) {
        Serial.println(F("[tb_mqtt] connected successfully!"));
        ++stats_.connect_count;
        was_connected_ = true;
        backfill_pacer_.reset();

        // Subscribe to RPC commands and Shared Attributes (QoS 1)
        mqtt_client_.subscribe(thingsboard_config::kTopicRpcRequestPattern, 1);
        mqtt_client_.subscribe(thingsboard_config::kTopicAttributes, 1);
        mqtt_client_.subscribe(thingsboard_config::kTopicAttributesResponsePattern, 1);

        // Send metadata attributes and pull latest shared thresholds upon connecting
        sendClientAttributes();
        requestSharedThresholds();
        return true;
    }

    const int rc = mqtt_client_.state();
    Serial.print(F("[tb_mqtt] connect failed, rc="));
    Serial.println(rc);
    logTlsErrorIfAvailable();
    if (rc == 4 || rc == 5) {
        Serial.println(F("[tb_mqtt] auth rejected (rc=4/5); verify device token or send TB_RESET_AUTH"));
    }
    return false;
}

void ThingsBoardClient::sendClientAttributes() {
    JsonDocument attr_doc;
    attr_doc["node_id"] = node_profile::kNodeId;
    attr_doc["role"] = node_profile::kNodeRole;
    attr_doc["env"] = node_profile::kBuildEnvName;
    attr_doc["temp_sensor"] = node_profile::kExpectedTempHumSensor;
    attr_doc["light_sensor"] = node_profile::kExpectedLightSensor;
    attr_doc["firmware_version"] = node_profile::kFirmwareVersion;
    attr_doc["current_fw_title"] = node_profile::kFirmwareTitle;
    attr_doc["current_fw_version"] = node_profile::kFirmwareVersion;
    attr_doc["mqtt_transport"] = "thingsboard_v1";
    attr_doc["tb_device_name"] = provision_mgr_.deviceName();
    attr_doc["auth_source"] =
        tb_auth::ProvisioningManager::sourceToString(provision_mgr_.credentialSource());
    attr_doc["tls_enabled"] = effective_use_tls_;
    if (automation_ptr_ != nullptr) {
        const AutomationThresholds& th = automation_ptr_->state().thresholds;
        attr_doc["light_on_lux"] = th.light_on_lux;
        attr_doc["light_off_lux"] = th.light_off_lux;
        attr_doc["fan_on_temp_c"] = th.fan_on_temp_c;
        attr_doc["fan_off_temp_c"] = th.fan_off_temp_c;
    }

    char attr_buf[512];
    serializeJson(attr_doc, attr_buf, sizeof(attr_buf));
    mqtt_client_.publish(thingsboard_config::kTopicAttributes, attr_buf);

    Serial.print(F("[tb_mqtt] client attributes sent: "));
    Serial.println(attr_buf);
}

void ThingsBoardClient::requestSharedThresholds() {
    char req_topic[64];
    snprintf(req_topic, sizeof(req_topic), "%s1", thingsboard_config::kTopicAttributesRequestPrefix);
    if (mqtt_client_.publish(req_topic, thingsboard_config::kSharedAttrRequestPayload)) {
        Serial.println(F("[tb_cfg] requested shared attributes (thresholds + OTA) from ThingsBoard"));
    }
}

void ThingsBoardClient::publishOtaStatus(ota_core::OtaState state, const char* fw_error) {
    if (!mqtt_client_.connected()) {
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
    mqtt_client_.publish(thingsboard_config::kTopicTelemetry, buf);
    Serial.print(F("[ota] status published: "));
    Serial.println(buf);
}

void ThingsBoardClient::resolveOtaHttpTarget(char* out_host,
                                             size_t out_host_size,
                                             uint16_t* out_port,
                                             bool* out_use_tls) const {
    if (out_host != nullptr && out_host_size > 0U) {
        if (thingsboard_config::kHttpServer[0] != '\0') {
            strncpy(out_host, thingsboard_config::kHttpServer, out_host_size - 1U);
            out_host[out_host_size - 1U] = '\0';
        } else {
            ota_core::deriveHttpHostFromMqttHost(effective_mqtt_host_, out_host, out_host_size);
        }
    }

    const bool is_tb_cloud = (out_host != nullptr && strcmp(out_host, "thingsboard.cloud") == 0);
    const uint16_t port = is_tb_cloud ? 443U : thingsboard_config::kHttpPort;
    bool use_tls = is_tb_cloud ? true : ((port == 443U) || effective_use_tls_);
    if (pending_ota_meta_.has_fw_url && pending_ota_meta_.fw_url[0] != '\0') {
        use_tls = (strncmp(pending_ota_meta_.fw_url, "https://", 8) == 0);
    }

    if (out_port != nullptr) {
        *out_port = port;
    }
    if (out_use_tls != nullptr) {
        *out_use_tls = use_tls;
    }
}

void ThingsBoardClient::executePendingOta() {
    pending_ota_exec_ = false;
    ota_sntp_wait_logged_ = false;

    publishOtaStatus(ota_core::OtaState::DOWNLOADING);
    for (int i = 0; i < 10; ++i) {
        mqtt_client_.loop();
        delay(15);
    }
    ota_esp32::EspOtaWatchdog::feed();

    // Free the MQTTS WiFiClientSecure session (~45KB heap) before opening HTTPS OTA download.
    mqtt_client_.disconnect();
    was_connected_ = false;

    char derived_host[tb_auth::RuntimeNetworkConfig::kMaxMqttHostLen + 1]{};
    uint16_t http_port = 443U;
    bool use_tls = true;
    resolveOtaHttpTarget(derived_host, sizeof(derived_host), &http_port, &use_tls);

    ota_esp32::DownloadConfig dl_cfg{};
    dl_cfg.http_host = derived_host;
    dl_cfg.http_port = http_port;
    dl_cfg.use_tls = use_tls;
    dl_cfg.root_ca_pem = thingsboard_config::kHttpsRootCaPem;
    dl_cfg.access_token = provision_mgr_.accessToken();
    dl_cfg.current_fw_version = node_profile::kFirmwareVersion;
    dl_cfg.preserve_sec_away = false;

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
        if (pre_reboot_cb_ != nullptr) {
            pre_reboot_cb_(pre_reboot_ctx_);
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

void ThingsBoardClient::publishThresholdAttributes(const char* sync_status) {
    if (automation_ptr_ == nullptr || !mqtt_client_.connected()) {
        return;
    }
    const AutomationThresholds& th = automation_ptr_->state().thresholds;
    JsonDocument doc;
    doc["light_on_lux"] = th.light_on_lux;
    doc["light_off_lux"] = th.light_off_lux;
    doc["fan_on_temp_c"] = th.fan_on_temp_c;
    doc["fan_off_temp_c"] = th.fan_off_temp_c;
    if (sync_status != nullptr) {
        doc["thresholds_sync_status"] = sync_status;
    }

    char buf[256];
    serializeJson(doc, buf, sizeof(buf));
    mqtt_client_.publish(thingsboard_config::kTopicAttributes, buf);
}

bool ThingsBoardClient::sendTelemetry(uint32_t now_ms,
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
    if (!mqtt_client_.publish(thingsboard_config::kTopicTelemetry, buf)) {
        Serial.println(F("[tb_mqtt] live telemetry publish failed; buffering"));
        return false;
    }

    last_telemetry_ms_ = now_ms;
    ++stats_.telemetry_sent_count;

    Serial.print(F("[tb_mqtt] telemetry published: "));
    Serial.println(buf);
    return true;
}

void ThingsBoardClient::enqueueOfflineTelemetry(uint32_t now_ms,
                                                const AutomationState& auto_state,
                                                const TelemetrySnapshot& telemetry) {
    QueuedEnvTelemetry item{};
    item.temperature_c = telemetry.temperature_c;
    item.humidity_pct = telemetry.humidity_pct;
    item.temp_hum_valid = telemetry.temp_hum_valid;
    item.light_lux = telemetry.light_lux;
    item.light_valid = telemetry.light_valid;
    item.lamp_on = auto_state.lamp_on;
    item.fan_on = auto_state.fan_on;
    item.mode = static_cast<uint8_t>(auto_state.mode);
    item.sensor_health = static_cast<uint8_t>(auto_state.sensor_health);
    item.uptime_ms = now_ms;
    item.ts_ms = currentEpochMs(now_ms);
    item.has_ts = (item.ts_ms > 0LL);

    const auto res = offline_queue_.push(item);
    ++stats_.offline_enqueued_count;
    Serial.print(F("[tb_offline] queued env telemetry size="));
    Serial.print(static_cast<unsigned long>(res.size_after));
    Serial.print(F("/"));
    Serial.print(static_cast<unsigned long>(offline_queue_.capacity()));
    if (res.dropped_oldest) {
        Serial.print(F(" dropped_total="));
        Serial.print(static_cast<unsigned long>(res.dropped_count_after));
    }
    Serial.println();
}

void ThingsBoardClient::drainOneOfflineTelemetry(uint32_t now_ms) {
    QueuedEnvTelemetry item{};
    if (!offline_queue_.peek(&item)) {
        return;
    }

    JsonDocument doc;
    JsonObject values = item.has_ts ? doc[0]["values"].to<JsonObject>() : doc.to<JsonObject>();
    if (item.has_ts) {
        doc[0]["ts"] = item.ts_ms;
    }
    if (item.temp_hum_valid) {
        values["temperature_c"] = serialized(String(item.temperature_c, 1));
        values["humidity_pct"] = serialized(String(item.humidity_pct, 1));
    }
    if (item.light_valid) {
        values["light_lux"] = serialized(String(item.light_lux, 1));
    }
    values["lamp_on"] = item.lamp_on;
    values["fan_on"] = item.fan_on;
    values["mode"] = AutomationController::modeToString(static_cast<DeviceMode>(item.mode));
    values["sensor_health"] =
        AutomationController::healthToString(static_cast<SensorHealth>(item.sensor_health));
    values["uptime_ms"] = item.uptime_ms;
    values["buffered"] = true;

    char buf[384];
    const size_t len = serializeJson(doc, buf, sizeof(buf));
    if (len > 0U && mqtt_client_.publish(thingsboard_config::kTopicTelemetry, buf)) {
        offline_queue_.pop();
        backfill_pacer_.onSuccess(now_ms);
        ++stats_.backfill_sent_count;
        Serial.print(F("[tb_backfill] drained 1 item, remaining="));
        Serial.println(static_cast<unsigned long>(offline_queue_.size()));
    } else {
        backfill_pacer_.onFailure(now_ms);
        Serial.print(F("[tb_backfill] publish failed; backoff_ms="));
        Serial.println(static_cast<unsigned long>(backfill_pacer_.currentBackoffMs()));
    }
}

void ThingsBoardClient::tick(uint32_t now_ms,
                             bool wifi_connected,
                             AutomationController& automation,
                             const TelemetrySnapshot& telemetry,
                             bool state_changed) {
    last_tick_ms_ = now_ms;
    automation_ptr_ = &automation;
    pollSerialAuthCommands();

    const bool ready_operational = (provision_mgr_.phase() == tb_auth::AuthPhase::READY_OPERATIONAL);
    const bool interval_elapsed =
        (static_cast<uint32_t>(now_ms - last_telemetry_ms_) >=
         thingsboard_config::kTelemetryIntervalMs);
    const bool should_sample = ready_operational && (interval_elapsed || state_changed);

    if (!wifi_connected) {
        if (was_connected_) {
            Serial.println(F("[tb_mqtt] wifi disconnected, dropping mqtt state"));
            ++stats_.disconnect_count;
            was_connected_ = false;
        }
        provision_mgr_.onNetworkDisconnected(now_ms);
        if (should_sample) {
            enqueueOfflineTelemetry(now_ms, automation.state(), telemetry);
            last_telemetry_ms_ = now_ms;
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
    } else if (effective_use_tls_) {
        if (!sntp_wait_logged_) {
            Serial.println(F("[tb_sntp] waiting up to 5s for UTC sync before TLS..."));
            sntp_wait_logged_ = true;
        }
        if (static_cast<uint32_t>(now_ms - sntp_start_ms_) <
            thingsboard_config::kSntpWaitTimeoutMs) {
            if (should_sample) {
                enqueueOfflineTelemetry(now_ms, automation.state(), telemetry);
                last_telemetry_ms_ = now_ms;
            }
            return;
        }
        if (!sntp_timeout_logged_) {
            Serial.println(F("[tb_sntp] sync timeout, attempting TLS handshake anyway"));
            sntp_timeout_logged_ = true;
        }
    }

    if (!ready_operational) {
        return;
    }

    if (!mqtt_client_.connected()) {
        if (was_connected_) {
            Serial.println(F("[tb_mqtt] connection lost"));
            ++stats_.disconnect_count;
            was_connected_ = false;
        }

        if (should_sample) {
            enqueueOfflineTelemetry(now_ms, automation.state(), telemetry);
            last_telemetry_ms_ = now_ms;
        }

        if (static_cast<uint32_t>(now_ms - last_reconnect_attempt_ms_) >=
            thingsboard_config::kReconnectIntervalMs) {
            reconnect(now_ms);
        }
        return;
    }

    // MQTT is connected
    mqtt_client_.loop();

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
    if (pending_ota_exec_) {
        bool ota_uses_tls = true;
        resolveOtaHttpTarget(nullptr, 0U, nullptr, &ota_uses_tls);
        if (ota_uses_tls && !isUtcTimeSynced() &&
            static_cast<uint32_t>(now_ms - sntp_start_ms_) <
                thingsboard_config::kSntpWaitTimeoutMs) {
            if (!ota_sntp_wait_logged_) {
                Serial.println(F("[ota] waiting up to 5s for UTC sync before HTTPS OTA..."));
                ota_sntp_wait_logged_ = true;
            }
        } else {
            executePendingOta();
            return;
        }
    }

    if (should_sample) {
        if (!sendTelemetry(now_ms, automation.state(), telemetry)) {
            enqueueOfflineTelemetry(now_ms, automation.state(), telemetry);
        }
        last_telemetry_ms_ = now_ms;
    } else if (!offline_queue_.empty() && backfill_pacer_.canAttemptDrain(now_ms)) {
        drainOneOfflineTelemetry(now_ms);
    }
}

}  // namespace node_env
