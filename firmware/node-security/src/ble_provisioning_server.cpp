#include "ble_provisioning_server.h"

#if defined(NODE_ENV_REAL)

#include <Arduino.h>
#include <NimBLEDevice.h>
#include <freertos/FreeRTOS.h>
#include <freertos/semphr.h>
#include <stdio.h>
#include <string.h>

#include "node_profile.h"

namespace ble_prov {

class BleProvisioningServer::ServerCallbacks final : public NimBLEServerCallbacks {
public:
    explicit ServerCallbacks(BleProvisioningServer* owner) : owner_(owner) {}

    void onConnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo) override {
        (void)pServer;
        (void)connInfo;
        if (owner_ != nullptr) {
            owner_->handleConnect();
        }
    }

    void onDisconnect(NimBLEServer* pServer, NimBLEConnInfo& connInfo, int reason) override {
        (void)pServer;
        (void)connInfo;
        (void)reason;
        if (owner_ != nullptr) {
            owner_->handleDisconnect();
        }
    }

private:
    BleProvisioningServer* owner_;
};

class BleProvisioningServer::ChallengeWriteCallback final : public NimBLECharacteristicCallbacks {
public:
    explicit ChallengeWriteCallback(BleProvisioningServer* owner) : owner_(owner) {}

    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        (void)connInfo;
        if (owner_ == nullptr || pCharacteristic == nullptr) {
            return;
        }
        const NimBLEAttValue val = pCharacteristic->getValue();
        owner_->handleChallengeWrite(val.data(), val.size());
    }

private:
    BleProvisioningServer* owner_;
};

class BleProvisioningServer::CertChunkCallback final : public NimBLECharacteristicCallbacks {
public:
    CertChunkCallback(BleProvisioningServer* owner, bool is_device_cert)
        : owner_(owner), is_device_cert_(is_device_cert) {}

    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        (void)connInfo;
        if (owner_ == nullptr || pCharacteristic == nullptr) {
            return;
        }
        const NimBLEAttValue val = pCharacteristic->getValue();
        owner_->handleCertChunkWrite(is_device_cert_, val.data(), val.size());
    }

private:
    BleProvisioningServer* owner_;
    bool is_device_cert_;
};

class BleProvisioningServer::ConfigWriteCallback final : public NimBLECharacteristicCallbacks {
public:
    explicit ConfigWriteCallback(BleProvisioningServer* owner) : owner_(owner) {}

    void onWrite(NimBLECharacteristic* pCharacteristic, NimBLEConnInfo& connInfo) override {
        (void)connInfo;
        if (owner_ == nullptr || pCharacteristic == nullptr) {
            return;
        }
        const NimBLEAttValue val = pCharacteristic->getValue();
        owner_->handleConfigWrite(val.data(), val.size());
    }

private:
    BleProvisioningServer* owner_;
};

void BleProvisioningServer::lock() {
    if (mutex_ != nullptr) {
        xSemaphoreTake(static_cast<SemaphoreHandle_t>(mutex_), portMAX_DELAY);
    }
}

void BleProvisioningServer::unlock() {
    if (mutex_ != nullptr) {
        xSemaphoreGive(static_cast<SemaphoreHandle_t>(mutex_));
    }
}

void BleProvisioningServer::resetCertCharacteristicsToChunkZero() {
    char chunk_buf[kCertChunkSize + 1U]{};
    size_t chunk_len = 0U;

    if (device_cert_char_ != nullptr) {
        if (extractChunk(dev_cert_b64_, dev_cert_b64_len_, 0U, kCertChunkSize,
                         chunk_buf, sizeof(chunk_buf), &chunk_len)) {
            static_cast<NimBLECharacteristic*>(device_cert_char_)
                ->setValue(reinterpret_cast<const uint8_t*>(chunk_buf), chunk_len);
        } else {
            static_cast<NimBLECharacteristic*>(device_cert_char_)->setValue("");
        }
    }

    if (inter_cert_char_ != nullptr) {
        if (extractChunk(inter_cert_b64_, inter_cert_b64_len_, 0U, kCertChunkSize,
                         chunk_buf, sizeof(chunk_buf), &chunk_len)) {
            static_cast<NimBLECharacteristic*>(inter_cert_char_)
                ->setValue(reinterpret_cast<const uint8_t*>(chunk_buf), chunk_len);
        } else {
            static_cast<NimBLECharacteristic*>(inter_cert_char_)->setValue("");
        }
    }
}

void BleProvisioningServer::handleConnect() {
    lock();
    controller_.resetConfigBuffer();
    config_pending_ = false;
    unlock();
    resetCertCharacteristicsToChunkZero();
    Serial.println(F("[ble_prov] client connected"));
}

void BleProvisioningServer::handleDisconnect() {
    lock();
    controller_.resetConfigBuffer();
    config_pending_ = false;
    const bool rebooting = controller_.isRebootScheduled();
    unlock();
    if (!rebooting) {
        Serial.println(F("[ble_prov] client disconnected; advertising active"));
    }
}

void BleProvisioningServer::handleChallengeWrite(const uint8_t* data, size_t len) {
    lock();
    controller_.onChallengeNonceWrite(data, len);
    unlock();
}

void BleProvisioningServer::handleCertChunkWrite(bool is_device_cert,
                                                 const uint8_t* data,
                                                 size_t len) {
    size_t idx = 0U;
    if (!parseChunkIndex(data, len, &idx)) {
        return;
    }

    const char* src = is_device_cert ? dev_cert_b64_ : inter_cert_b64_;
    const size_t src_len = is_device_cert ? dev_cert_b64_len_ : inter_cert_b64_len_;
    NimBLECharacteristic* ch = static_cast<NimBLECharacteristic*>(
        is_device_cert ? device_cert_char_ : inter_cert_char_);
    if (ch == nullptr) {
        return;
    }

    char chunk_buf[kCertChunkSize + 1U]{};
    size_t chunk_len = 0U;
    if (extractChunk(src, src_len, idx, kCertChunkSize, chunk_buf, sizeof(chunk_buf), &chunk_len)) {
        ch->setValue(reinterpret_cast<const uint8_t*>(chunk_buf), chunk_len);
    } else {
        ch->setValue("");
    }
    ch->notify();
}

void BleProvisioningServer::handleConfigWrite(const uint8_t* data, size_t len) {
    lock();
    const ConfigWriteOutcome outcome = controller_.onConfigWrite(data, len);
    if (outcome == ConfigWriteOutcome::READY) {
        config_pending_ = true;
    }
    unlock();
}

void BleProvisioningServer::syncDirtyCharacteristics() {
    char sig_copy[kMaxSignatureB64Len]{};
    char status_copy[kMaxStatusLen]{};
    bool send_sig = false;
    bool send_status = false;

    lock();
    if (controller_.consumeSignatureDirty()) {
        snprintf(sig_copy, sizeof(sig_copy), "%s", controller_.signatureBase64());
        send_sig = true;
    }
    if (controller_.consumeStatusDirty()) {
        snprintf(status_copy, sizeof(status_copy), "%s", controller_.statusString());
        send_status = true;
    }
    unlock();

    if (send_sig && signature_char_ != nullptr) {
        NimBLECharacteristic* sig_ch = static_cast<NimBLECharacteristic*>(signature_char_);
        sig_ch->setValue(reinterpret_cast<const uint8_t*>(sig_copy), strlen(sig_copy));
        sig_ch->notify();
    }
    if (send_status && status_char_ != nullptr) {
        NimBLECharacteristic* st_ch = static_cast<NimBLECharacteristic*>(status_char_);
        st_ch->setValue(reinterpret_cast<const uint8_t*>(status_copy), strlen(status_copy));
        st_ch->notify();
    }
}

bool BleProvisioningServer::begin(const pki_attestation::X509AttestationSigner& signer) {
    if (active_) {
        return true;
    }

    if (mutex_ == nullptr) {
        mutex_ = xSemaphoreCreateMutex();
        if (mutex_ == nullptr) {
            return false;
        }
    }

    controller_.resetSession();
    config_pending_ = false;
    memset(dev_cert_b64_, 0, sizeof(dev_cert_b64_));
    dev_cert_b64_len_ = 0U;
    memset(inter_cert_b64_, 0, sizeof(inter_cert_b64_));
    inter_cert_b64_len_ = 0U;

    const char* sn = node_profile::kNodeId;
    const char* mc = "UNPROVISIONED";
    if (signer.isProvisioned()) {
        const auto& mat = signer.material();
        sn = mat.serial_number;
        mc = mat.model_code;
        if (!signer.encodeDeviceCertBase64(dev_cert_b64_, sizeof(dev_cert_b64_), &dev_cert_b64_len_) ||
            !signer.encodeIntermediateCertBase64(
                inter_cert_b64_, sizeof(inter_cert_b64_), &inter_cert_b64_len_)) {
            Serial.println(F("[ble_prov] failed to encode PKI certificates"));
        }
    } else {
        Serial.println(F("[ble_prov] warning: PKI not provisioned; attestation signing disabled"));
    }

    snprintf(adv_name_, sizeof(adv_name_), "SmartHome-%s", sn);

    char device_info_json[kMaxDeviceInfoJsonLen]{};
    size_t device_info_len = 0U;
    buildDeviceInfoJson(sn, mc, dev_cert_b64_len_, inter_cert_b64_len_, kCertChunkSize,
                        device_info_json, sizeof(device_info_json), &device_info_len);

    if (!NimBLEDevice::init(adv_name_)) {
        Serial.println(F("[ble_prov] NimBLEDevice::init failed"));
        return false;
    }
    NimBLEDevice::setMTU(512);

    NimBLEServer* server = NimBLEDevice::createServer();
    server->advertiseOnDisconnect(true);
    server->setCallbacks(new ServerCallbacks(this), true);
    server_ = server;

    NimBLEService* service = server->createService(kServiceUuid);

    NimBLECharacteristic* info_ch = service->createCharacteristic(
        kCharDeviceInfoUuid, NIMBLE_PROPERTY::READ, kMaxDeviceInfoJsonLen);
    info_ch->setValue(reinterpret_cast<const uint8_t*>(device_info_json), device_info_len);
    device_info_char_ = info_ch;

    NimBLECharacteristic* chal_ch = service->createCharacteristic(
        kCharChallengeNonceUuid, NIMBLE_PROPERTY::WRITE, kMaxNonceLen);
    chal_ch->setCallbacks(new ChallengeWriteCallback(this));
    challenge_char_ = chal_ch;

    NimBLECharacteristic* dev_ch = service->createCharacteristic(
        kCharDeviceCertUuid,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::NOTIFY,
        kCertChunkSize);
    dev_ch->setCallbacks(new CertChunkCallback(this, true));
    device_cert_char_ = dev_ch;

    NimBLECharacteristic* inter_ch = service->createCharacteristic(
        kCharIntermediateCertUuid,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::NOTIFY,
        kCertChunkSize);
    inter_ch->setCallbacks(new CertChunkCallback(this, false));
    inter_cert_char_ = inter_ch;

    NimBLECharacteristic* sig_ch = service->createCharacteristic(
        kCharNonceSignatureUuid,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::NOTIFY,
        kMaxSignatureB64Len);
    sig_ch->setValue("");
    signature_char_ = sig_ch;

    NimBLECharacteristic* cfg_ch = service->createCharacteristic(
        kCharProvisionConfigUuid, NIMBLE_PROPERTY::WRITE, kMaxConfigJsonLen);
    cfg_ch->setCallbacks(new ConfigWriteCallback(this));
    config_char_ = cfg_ch;

    NimBLECharacteristic* st_ch = service->createCharacteristic(
        kCharProvisionStatusUuid,
        NIMBLE_PROPERTY::READ | NIMBLE_PROPERTY::NOTIFY,
        kMaxStatusLen);
    st_ch->setValue(controller_.statusString());
    status_char_ = st_ch;

    resetCertCharacteristicsToChunkZero();

    if (!service->start()) {
        Serial.println(F("[ble_prov] GATT service start failed"));
        NimBLEDevice::deinit(true);
        return false;
    }

    NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
    adv->addServiceUUID(kServiceUuid);
    adv->setName(adv_name_);
    adv->enableScanResponse(true);
    if (!adv->start()) {
        Serial.println(F("[ble_prov] BLE advertising start failed"));
        NimBLEDevice::deinit(true);
        return false;
    }

    active_ = true;
    Serial.print(F("[ble_prov] pairing mode active adv="));
    Serial.print(adv_name_);
    Serial.print(F(" service="));
    Serial.print(kServiceUuid);
    Serial.print(F(" free_heap="));
    Serial.println(ESP.getFreeHeap());
    return true;
}

void BleProvisioningServer::tick(uint32_t now_ms,
                                 pki_attestation::X509AttestationSigner& signer,
                                 ApplyConfigFn apply_fn,
                                 void* apply_ctx) {
    if (!active_) {
        return;
    }

    char nonce_to_sign[kMaxNonceLen + 1U]{};
    bool has_nonce = false;
    char cfg_json[kMaxConfigJsonLen + 1U]{};
    size_t cfg_len = 0U;
    bool has_config = false;

    lock();
    has_nonce = controller_.consumePendingNonce(nonce_to_sign, sizeof(nonce_to_sign));
    if (config_pending_) {
        cfg_len = controller_.configJsonLen();
        if (cfg_len > 0U && cfg_len < sizeof(cfg_json)) {
            memcpy(cfg_json, controller_.configJson(), cfg_len + 1U);
            has_config = true;
        }
        config_pending_ = false;
    }
    unlock();

    if (has_nonce) {
        char sig_b64[pki_attestation::X509AttestationSigner::kMaxSignatureB64Size]{};
        bool self_ok = false;
        const bool sign_ok = signer.signNonceBase64(nonce_to_sign, sig_b64, sizeof(sig_b64), &self_ok);

        lock();
        if (sign_ok && self_ok) {
            controller_.onSigningComplete(true, sig_b64);
        } else if (!signer.isProvisioned()) {
            controller_.onSigningComplete(false, nullptr, "pki_not_provisioned");
        } else {
            controller_.onSigningComplete(false, nullptr, "sign_or_verify_failed");
        }
        unlock();

        Serial.print(F("[ble_prov] challenge signed ok="));
        Serial.println((sign_ok && self_ok) ? F("true") : F("false"));
    }

    if (has_config) {
        bool applied = false;
        if (apply_fn != nullptr) {
            applied = apply_fn(cfg_json, cfg_len, apply_ctx);
        }

        lock();
        controller_.onConfigApplyResult(
            applied, now_ms, applied ? nullptr : "invalid_config_or_missing_wifi");
        unlock();

        Serial.print(F("[ble_prov] config applied="));
        Serial.println(applied ? F("true") : F("false"));
    }

    syncDirtyCharacteristics();

    bool reboot_now = false;
    lock();
    reboot_now = controller_.shouldRebootNow(now_ms);
    unlock();

    if (reboot_now) {
        Serial.println(F("[ble_prov] config saved; deinit BLE and rebooting..."));
        Serial.flush();
        stopAndDeinit();
        ESP.restart();
    }
}

void BleProvisioningServer::stopAndDeinit() {
    if (!active_) {
        return;
    }
    active_ = false;
    NimBLEDevice::stopAdvertising();
    NimBLEDevice::deinit(true);
    server_ = nullptr;
    device_info_char_ = nullptr;
    challenge_char_ = nullptr;
    device_cert_char_ = nullptr;
    inter_cert_char_ = nullptr;
    signature_char_ = nullptr;
    config_char_ = nullptr;
    status_char_ = nullptr;
}

}  // namespace ble_prov

#else  // !defined(NODE_ENV_REAL)

namespace ble_prov {

bool BleProvisioningServer::begin(const pki_attestation::X509AttestationSigner& signer) {
    (void)signer;
    active_ = false;
    return false;
}

void BleProvisioningServer::tick(uint32_t now_ms,
                                 pki_attestation::X509AttestationSigner& signer,
                                 ApplyConfigFn apply_fn,
                                 void* apply_ctx) {
    (void)now_ms;
    (void)signer;
    (void)apply_fn;
    (void)apply_ctx;
}

void BleProvisioningServer::stopAndDeinit() {
    active_ = false;
}

}  // namespace ble_prov

#endif
