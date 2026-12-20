#include "ota_esp32.h"

#include <Arduino.h>
#include <HTTPClient.h>
#include <Preferences.h>
#include <Update.h>
#include <WiFiClient.h>
#include <WiFiClientSecure.h>
#include <esp_ota_ops.h>
#include <esp_task_wdt.h>
#include <mbedtls/md.h>
#include <memory>
#include <new>
#include <stdio.h>
#include <string.h>

namespace ota_esp32 {
namespace {

constexpr const char* kKeyPending = "pend";
constexpr const char* kKeyAttempts = "att";
constexpr const char* kKeyRolledBack = "rb";
constexpr const char* kKeyTargetVer = "tver";
constexpr const char* kKeyPrevVer = "pver";
constexpr const char* kKeyLastErr = "err";
constexpr const char* kKeySecAway = "sec_away";

constexpr size_t kChunkBufSize = 2048U;
constexpr uint32_t kStreamIdleTimeoutMs = 15000UL;
constexpr uint8_t kMaxHttpGetAttempts = 3U;
constexpr uint32_t kHttpRetryBackoffMs = 1000UL;
constexpr uint16_t kHttpTimeoutMs = 10000U;
constexpr int32_t kHttpConnectTimeoutMs = 8000;

void delayFeedingWatchdog(uint32_t total_ms) {
    uint32_t elapsed = 0UL;
    while (elapsed < total_ms) {
        EspOtaWatchdog::feed();
        const uint32_t step = (total_ms - elapsed > 100UL) ? 100UL : (total_ms - elapsed);
        delay(step);
        elapsed += step;
    }
    EspOtaWatchdog::feed();
}

void copyBounded(char* dst, size_t dst_size, const char* src) {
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

void copyJsonString(JsonVariantConst val, char* dst, size_t dst_size, bool* out_present) {
    if (val.is<const char*>()) {
        const char* s = val.as<const char*>();
        if (s != nullptr) {
            copyBounded(dst, dst_size, s);
            if (out_present != nullptr) {
                *out_present = (dst[0] != '\0');
            }
        }
    }
}

struct MbedtlsMdGuard {
    mbedtls_md_context_t ctx{};
    bool initialized = false;

    MbedtlsMdGuard() {
        mbedtls_md_init(&ctx);
        initialized = true;
    }

    ~MbedtlsMdGuard() {
        if (initialized) {
            mbedtls_md_free(&ctx);
        }
    }

    MbedtlsMdGuard(const MbedtlsMdGuard&) = delete;
    MbedtlsMdGuard& operator=(const MbedtlsMdGuard&) = delete;
};

}  // namespace

bool EspOtaWatchdog::begin(uint32_t timeout_ms) {
    esp_task_wdt_config_t cfg{};
    cfg.timeout_ms = timeout_ms;
    cfg.idle_core_mask = 0U;
    cfg.trigger_panic = true;

    esp_err_t err = esp_task_wdt_init(&cfg);
    if (err == ESP_ERR_INVALID_STATE) {
        err = esp_task_wdt_reconfigure(&cfg);
    }
    if (err != ESP_OK) {
        Serial.print(F("[wdt] init/reconfigure failed err="));
        Serial.println(static_cast<int>(err));
        return false;
    }

    err = esp_task_wdt_add(nullptr);
    if (err != ESP_OK && err != ESP_ERR_INVALID_ARG) {
        Serial.print(F("[wdt] add loopTask failed err="));
        Serial.println(static_cast<int>(err));
        return false;
    }

    Serial.print(F("[wdt] hardware task watchdog armed timeout_ms="));
    Serial.println(timeout_ms);
    return true;
}

void EspOtaWatchdog::feed() {
    esp_task_wdt_reset();
}

bool NvsBootVerifyStore::load(ota_core::BootVerifyRecord* out_record, bool* out_sec_away) const {
    if (out_record == nullptr) {
        return false;
    }
    *out_record = ota_core::BootVerifyRecord{};
    if (out_sec_away != nullptr) {
        *out_sec_away = false;
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, true)) {
        return false;
    }

    out_record->pending_verify = prefs.getBool(kKeyPending, false);
    out_record->boot_attempts = prefs.getUChar(kKeyAttempts, 0U);
    out_record->rolled_back = prefs.getBool(kKeyRolledBack, false);
    prefs.getString(kKeyTargetVer, out_record->target_version, sizeof(out_record->target_version));
    out_record->target_version[sizeof(out_record->target_version) - 1U] = '\0';
    prefs.getString(kKeyPrevVer, out_record->previous_version, sizeof(out_record->previous_version));
    out_record->previous_version[sizeof(out_record->previous_version) - 1U] = '\0';
    prefs.getString(kKeyLastErr, out_record->last_error, sizeof(out_record->last_error));
    out_record->last_error[sizeof(out_record->last_error) - 1U] = '\0';
    if (out_sec_away != nullptr) {
        *out_sec_away = prefs.getBool(kKeySecAway, false);
    }

    prefs.end();
    return true;
}

bool NvsBootVerifyStore::save(const ota_core::BootVerifyRecord& record, bool sec_away) {
    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }

    bool ok = (prefs.putBool(kKeyPending, record.pending_verify) > 0U);
    ok = ok && (prefs.putUChar(kKeyAttempts, record.boot_attempts) > 0U);
    ok = ok && (prefs.putBool(kKeyRolledBack, record.rolled_back) > 0U);
    prefs.putString(kKeyTargetVer, record.target_version);
    prefs.putString(kKeyPrevVer, record.previous_version);
    prefs.putString(kKeyLastErr, record.last_error);
    prefs.putBool(kKeySecAway, sec_away);
    prefs.end();
    return ok;
}

bool NvsBootVerifyStore::clearSecAwayFlag() {
    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }
    prefs.putBool(kKeySecAway, false);
    prefs.end();
    return true;
}

void EspBootGuard::begin(const char* current_fw_version) {
    const esp_partition_t* running_part = esp_ota_get_running_partition();
    Serial.print(F("[ota_boot] running partition="));
    Serial.print(running_part != nullptr ? running_part->label : "?");
    Serial.print(F(" version="));
    Serial.println(current_fw_version != nullptr ? current_fw_version : "?");

    bool sec_away = false;
    store_.load(&record_, &sec_away);
    restore_sec_away_ = sec_away;

    const ota_core::BootAction action = ota_core::BootVerifyPolicy::onBoot(&record_);
    if (action == ota_core::BootAction::ROLLBACK_TO_PREVIOUS) {
        Serial.println(F("[ota_boot] max boot attempts exceeded; rolling back to previous slot..."));
        store_.save(record_, sec_away);

        const esp_partition_t* next_part = esp_ota_get_next_update_partition(nullptr);
        const esp_partition_t* running_part = esp_ota_get_running_partition();
        if (next_part != nullptr && next_part != running_part) {
            const esp_err_t err = esp_ota_set_boot_partition(next_part);
            if (err == ESP_OK) {
                Serial.print(F("[ota_boot] switched boot partition to "));
                Serial.println(next_part->label);
                Serial.flush();
                ESP.restart();
            }
            Serial.print(F("[ota_boot] rollback set_boot_partition failed err="));
            Serial.println(static_cast<int>(err));
        }
        pending_rollback_report_ = true;
        return;
    }

    if (action == ota_core::BootAction::AWAIT_SELF_TEST) {
        store_.save(record_, sec_away);
        Serial.print(F("[ota_boot] awaiting self-test for version="));
        Serial.print(current_fw_version != nullptr ? current_fw_version : "?");
        Serial.print(F(" attempt="));
        Serial.print(record_.boot_attempts);
        Serial.print(F("/"));
        Serial.println(ota_core::BootVerifyPolicy::kDefaultMaxBootAttempts);
        return;
    }

    if (record_.rolled_back) {
        pending_rollback_report_ = true;
        Serial.print(F("[ota_boot] booted after rollback; previous_ver="));
        Serial.println(current_fw_version != nullptr ? current_fw_version : "?");
    }
}

bool EspBootGuard::confirmSelfTestPassed() {
    const esp_partition_t* running = esp_ota_get_running_partition();
    esp_ota_img_states_t ota_state = ESP_OTA_IMG_UNDEFINED;
    if (running != nullptr && esp_ota_get_state_partition(running, &ota_state) == ESP_OK) {
        if (ota_state == ESP_OTA_IMG_PENDING_VERIFY) {
            esp_ota_mark_app_valid_cancel_rollback();
        }
    }

    if (restore_sec_away_) {
        restore_sec_away_ = false;
        store_.clearSecAwayFlag();
    }

    if (ota_core::BootVerifyPolicy::onSelfTestPassed(&record_)) {
        store_.save(record_, false);
        Serial.println(F("[ota_boot] self-test passed; new firmware verified"));
        return true;
    }
    return false;
}

void EspBootGuard::clearRollbackReport() {
    if (!pending_rollback_report_ && !record_.rolled_back) {
        return;
    }
    pending_rollback_report_ = false;
    record_.rolled_back = false;
    record_.last_error[0] = '\0';
    store_.save(record_, false);
}

DownloadResult EspOtaDownloader::downloadAndFlash(const ota_core::OtaMetadata& meta,
                                                const DownloadConfig& cfg) {
    DownloadResult result{};
    const uint32_t start_ms = millis();

    const uint32_t free_sketch = static_cast<uint32_t>(ESP.getFreeSketchSpace());
    if (meta.fw_size == 0UL || meta.fw_size > free_sketch) {
        snprintf(result.error_reason, sizeof(result.error_reason),
                 "insufficient_space_%lu_gt_%lu",
                 static_cast<unsigned long>(meta.fw_size),
                 static_cast<unsigned long>(free_sketch));
        return result;
    }

    if (!meta.has_fw_url && (cfg.access_token == nullptr || cfg.access_token[0] == '\0' ||
                             cfg.http_host == nullptr || cfg.http_host[0] == '\0')) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "missing_http_target_config");
        return result;
    }

    if (cfg.use_tls && !cfg.use_builtin_ca_bundle &&
        (cfg.root_ca_pem == nullptr || cfg.root_ca_pem[0] == '\0')) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "missing_root_ca");
        return result;
    }

    std::unique_ptr<uint8_t[]> chunk_buf(new (std::nothrow) uint8_t[kChunkBufSize]);
    if (!chunk_buf) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "oom_chunk_buffer");
        return result;
    }

    char path[256]{};
    if (!(meta.has_fw_url && meta.fw_url[0] != '\0')) {
        if (!ota_core::buildThingsBoardFirmwarePath(
                cfg.access_token, meta.fw_title, meta.fw_version, path, sizeof(path))) {
            copyBounded(result.error_reason, sizeof(result.error_reason), "url_encode_overflow");
            return result;
        }
    }

    std::unique_ptr<WiFiClient> plain_client;
    std::unique_ptr<WiFiClientSecure> tls_client;
    std::unique_ptr<HTTPClient> http;
    int http_code = 0;

    for (uint8_t attempt = 1U; attempt <= kMaxHttpGetAttempts; ++attempt) {
        plain_client.reset(new (std::nothrow) WiFiClient());
        tls_client.reset(new (std::nothrow) WiFiClientSecure());
        http.reset(new (std::nothrow) HTTPClient());
        if (!plain_client || !tls_client || !http) {
            copyBounded(result.error_reason, sizeof(result.error_reason), "oom_http_client");
            return result;
        }

        http->setReuse(false);
        http->setFollowRedirects(HTTPC_STRICT_FOLLOW_REDIRECTS);
        http->setConnectTimeout(kHttpConnectTimeoutMs);
        http->setTimeout(kHttpTimeoutMs);

        bool begun = false;
        if (meta.has_fw_url && meta.fw_url[0] != '\0') {
            if (cfg.use_tls) {
                if (cfg.use_builtin_ca_bundle) {
                    tls_client->useBuiltinCACertBundle();
                } else {
                    tls_client->setCACert(cfg.root_ca_pem);
                }
                begun = http->begin(*tls_client, meta.fw_url);
            } else {
                begun = http->begin(*plain_client, meta.fw_url);
            }
        } else {
            if (cfg.use_tls) {
                if (cfg.use_builtin_ca_bundle) {
                    tls_client->useBuiltinCACertBundle();
                } else {
                    tls_client->setCACert(cfg.root_ca_pem);
                }
                begun = http->begin(*tls_client, cfg.http_host, cfg.http_port, path, true);
            } else {
                begun = http->begin(*plain_client, cfg.http_host, cfg.http_port, path, false);
            }
        }

        if (!begun) {
            copyBounded(result.error_reason, sizeof(result.error_reason), "http_begin_failed");
            http->end();
            if (attempt < kMaxHttpGetAttempts) {
                Serial.print(F("[ota_http] begin failed attempt="));
                Serial.print(attempt);
                Serial.println(F("; retrying..."));
                delayFeedingWatchdog(kHttpRetryBackoffMs);
                continue;
            }
            return result;
        }

        EspOtaWatchdog::feed();
        http_code = http->GET();
        EspOtaWatchdog::feed();

        if (http_code == HTTP_CODE_OK) {
            break;
        }

        if (http_code < 0 && cfg.use_tls) {
            char tls_err[64]{};
            const int tls_rc = tls_client->lastError(tls_err, sizeof(tls_err));
            if (tls_rc != 0) {
                Serial.print(F("[ota_tls] lastError="));
                Serial.print(tls_rc);
                Serial.print(F(" msg="));
                Serial.println(tls_err);
            }
        }
        Serial.print(F("[ota_http] GET failed attempt="));
        Serial.print(attempt);
        Serial.print(F("/"));
        Serial.print(kMaxHttpGetAttempts);
        Serial.print(F(" code="));
        Serial.print(http_code);
        Serial.print(F(" desc="));
        Serial.println(http->errorToString(http_code));
        snprintf(result.error_reason, sizeof(result.error_reason), "http_status_%d", http_code);
        http->end();
        tls_client->stop();
        plain_client->stop();

        const bool retryable = (http_code < 0);
        if (!retryable || attempt >= kMaxHttpGetAttempts) {
            return result;
        }
        Serial.println(F("[ota_http] transient transport error; retrying..."));
        delayFeedingWatchdog(kHttpRetryBackoffMs);
    }

    const int content_len = http->getSize();
    if (content_len > 0 && static_cast<uint32_t>(content_len) != meta.fw_size) {
        snprintf(result.error_reason, sizeof(result.error_reason),
                 "content_len_mismatch_%d", content_len);
        http->end();
        return result;
    }

    MbedtlsMdGuard md_guard;
    const mbedtls_md_info_t* md_info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if (md_info == nullptr ||
        mbedtls_md_setup(&md_guard.ctx, md_info, 0) != 0 ||
        mbedtls_md_starts(&md_guard.ctx) != 0) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "sha256_init_failed");
        http->end();
        return result;
    }

    if (!Update.begin(meta.fw_size, U_FLASH)) {
        snprintf(result.error_reason, sizeof(result.error_reason),
                 "update_begin_err_%u", static_cast<unsigned int>(Update.getError()));
        http->end();
        return result;
    }

    WiFiClient* stream = http->getStreamPtr();
    uint32_t total_written = 0UL;
    uint32_t last_data_ms = millis();
    uint8_t next_log_pct = 10U;

    while (total_written < meta.fw_size) {
        EspOtaWatchdog::feed();
        const int avail = stream->available();
        if (avail > 0) {
            const uint32_t remaining = meta.fw_size - total_written;
            const size_t to_read = (static_cast<size_t>(avail) < kChunkBufSize)
                                       ? static_cast<size_t>(avail)
                                       : kChunkBufSize;
            const size_t capped_read = (to_read < remaining) ? to_read : static_cast<size_t>(remaining);
            const int read_bytes = stream->readBytes(chunk_buf.get(), capped_read);
            if (read_bytes > 0) {
                last_data_ms = millis();
                const size_t written = Update.write(chunk_buf.get(), static_cast<size_t>(read_bytes));
                if (written != static_cast<size_t>(read_bytes)) {
                    snprintf(result.error_reason, sizeof(result.error_reason),
                             "flash_write_err_%u", static_cast<unsigned int>(Update.getError()));
                    Update.abort();
                    http->end();
                    return result;
                }
                if (mbedtls_md_update(&md_guard.ctx, chunk_buf.get(), static_cast<size_t>(read_bytes)) != 0) {
                    copyBounded(result.error_reason, sizeof(result.error_reason), "sha256_update_failed");
                    Update.abort();
                    http->end();
                    return result;
                }
                total_written += static_cast<uint32_t>(written);

                const uint8_t pct = static_cast<uint8_t>(
                    (static_cast<uint64_t>(total_written) * 100ULL) / meta.fw_size);
                if (pct >= next_log_pct) {
                    Serial.print(F("[ota] download progress="));
                    Serial.print(pct);
                    Serial.println(F("%"));
                    next_log_pct = static_cast<uint8_t>(pct + 10U);
                }
            }
        } else {
            if (!http->connected() && stream->available() == 0) {
                break;
            }
            if (static_cast<uint32_t>(millis() - last_data_ms) >= kStreamIdleTimeoutMs) {
                copyBounded(result.error_reason, sizeof(result.error_reason), "stream_timeout");
                Update.abort();
                http->end();
                return result;
            }
            delay(5);
        }
    }

    http->end();
    EspOtaWatchdog::feed();

    if (total_written != meta.fw_size) {
        snprintf(result.error_reason, sizeof(result.error_reason),
                 "incomplete_download_%lu_of_%lu",
                 static_cast<unsigned long>(total_written),
                 static_cast<unsigned long>(meta.fw_size));
        Update.abort();
        return result;
    }

    uint8_t digest[32]{};
    if (mbedtls_md_finish(&md_guard.ctx, digest) != 0) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "sha256_finish_failed");
        Update.abort();
        return result;
    }

    char computed_hex[65]{};
    ota_core::digestToLowerHex(digest, computed_hex);
    if (!ota_core::constantTimeHexEquals(computed_hex, meta.fw_checksum)) {
        copyBounded(result.error_reason, sizeof(result.error_reason), "sha256_checksum_mismatch");
        Update.abort();
        return result;
    }

    if (!Update.end(false)) {
        snprintf(result.error_reason, sizeof(result.error_reason),
                 "update_end_err_%u", static_cast<unsigned int>(Update.getError()));
        Update.abort();
        return result;
    }

    ota_core::BootVerifyRecord next_rec{};
    ota_core::BootVerifyPolicy::preparePendingOta(
        &next_rec, cfg.current_fw_version, meta.fw_version);
    NvsBootVerifyStore store;
    if (!store.save(next_rec, cfg.preserve_sec_away)) {
        Serial.println(F("[ota] warning: failed to save pending boot verify flag in NVS"));
    }

    result.success = true;
    result.bytes_written = total_written;
    result.elapsed_ms = static_cast<uint32_t>(millis() - start_ms);
    return result;
}

bool extractOtaMetadata(JsonObjectConst attr_obj, ota_core::OtaMetadata* out_meta) {
    if (attr_obj.isNull() || out_meta == nullptr) {
        return false;
    }
    *out_meta = ota_core::OtaMetadata{};

    copyJsonString(attr_obj["fw_title"], out_meta->fw_title, sizeof(out_meta->fw_title),
                   &out_meta->has_fw_title);
    copyJsonString(attr_obj["fw_version"], out_meta->fw_version, sizeof(out_meta->fw_version),
                   &out_meta->has_fw_version);
    copyJsonString(attr_obj["fw_checksum"], out_meta->fw_checksum, sizeof(out_meta->fw_checksum),
                   &out_meta->has_fw_checksum);
    copyJsonString(attr_obj["fw_checksum_algorithm"], out_meta->fw_checksum_algorithm,
                   sizeof(out_meta->fw_checksum_algorithm), &out_meta->has_fw_checksum_algorithm);
    copyJsonString(attr_obj["fw_url"], out_meta->fw_url, sizeof(out_meta->fw_url),
                   &out_meta->has_fw_url);
    copyJsonString(attr_obj["fw_tag"], out_meta->fw_tag, sizeof(out_meta->fw_tag),
                   &out_meta->has_fw_tag);

    JsonVariantConst size_var = attr_obj["fw_size"];
    if (size_var.is<uint32_t>() || size_var.is<int64_t>()) {
        const int64_t raw = size_var.as<int64_t>();
        if (raw > 0LL && raw <= 0xFFFFFFFFLL) {
            out_meta->fw_size = static_cast<uint32_t>(raw);
            out_meta->has_fw_size = true;
        }
    }

    return out_meta->has_fw_title || out_meta->has_fw_version || out_meta->has_fw_checksum ||
           out_meta->has_fw_size || out_meta->has_fw_url;
}

}  // namespace ota_esp32
