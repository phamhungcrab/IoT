#pragma once

#include <ArduinoJson.h>
#include <stddef.h>
#include <stdint.h>

#include "ota_core.h"

namespace ota_esp32 {

class EspOtaWatchdog {
public:
    static constexpr uint32_t kDefaultTimeoutMs = 15000UL;

    static bool begin(uint32_t timeout_ms = kDefaultTimeoutMs);
    static void feed();
};

class NvsBootVerifyStore {
public:
    static constexpr const char* kNamespace = "ota_boot";

    bool load(ota_core::BootVerifyRecord* out_record, bool* out_sec_away = nullptr) const;
    bool save(const ota_core::BootVerifyRecord& record, bool sec_away = false);
    bool clearSecAwayFlag();
};

class EspBootGuard {
public:
    void begin(const char* current_fw_version);

    bool isPendingVerify() const { return record_.pending_verify; }
    bool hasPendingRollbackReport() const { return pending_rollback_report_; }
    bool shouldRestoreSecAway() const { return restore_sec_away_; }
    const ota_core::BootVerifyRecord& record() const { return record_; }

    // Call once Wi-Fi + ThingsBoard MQTT are connected and stable.
    // Returns true if a new OTA firmware just passed verification and should report UPDATED.
    bool confirmSelfTestPassed();
    void clearRollbackReport();

private:
    NvsBootVerifyStore store_;
    ota_core::BootVerifyRecord record_{};
    bool pending_rollback_report_ = false;
    bool restore_sec_away_ = false;
};

struct DownloadConfig {
    const char* http_host = nullptr;
    uint16_t http_port = 443U;
    bool use_tls = true;
    bool use_builtin_ca_bundle = false;
    const char* root_ca_pem = nullptr;
    const char* access_token = nullptr;
    const char* current_fw_version = nullptr;
    bool preserve_sec_away = false;
};

struct DownloadResult {
    bool success = false;
    uint32_t bytes_written = 0UL;
    uint32_t elapsed_ms = 0UL;
    char error_reason[64]{};
};

class EspOtaDownloader {
public:
    static DownloadResult downloadAndFlash(const ota_core::OtaMetadata& meta,
                                           const DownloadConfig& cfg);
};

bool extractOtaMetadata(JsonObjectConst attr_obj, ota_core::OtaMetadata* out_meta);

}  // namespace ota_esp32
