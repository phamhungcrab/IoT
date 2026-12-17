#pragma once

#include <stddef.h>
#include <stdint.h>

#include "ble_provisioning_protocol.h"
#include "x509_attestation_signer.h"

namespace ble_prov {

class BleProvisioningServer {
public:
    using ApplyConfigFn = bool (*)(const char* json, size_t len, void* ctx);

    bool begin(const pki_attestation::X509AttestationSigner& signer);
    void tick(uint32_t now_ms,
              pki_attestation::X509AttestationSigner& signer,
              ApplyConfigFn apply_fn,
              void* apply_ctx);
    void stopAndDeinit();

    bool isActive() const { return active_; }
    const char* deviceName() const { return adv_name_; }
    ProvisionState state() const { return controller_.state(); }

private:
    bool active_ = false;
    char adv_name_[32]{};
    BleProvisioningController controller_{};

#if defined(NODE_ENV_REAL)
    class ServerCallbacks;
    class ChallengeWriteCallback;
    class CertChunkCallback;
    class ConfigWriteCallback;

    void* mutex_ = nullptr;
    void* server_ = nullptr;
    void* device_info_char_ = nullptr;
    void* challenge_char_ = nullptr;
    void* device_cert_char_ = nullptr;
    void* inter_cert_char_ = nullptr;
    void* signature_char_ = nullptr;
    void* config_char_ = nullptr;
    void* status_char_ = nullptr;

    char dev_cert_b64_[pki_attestation::X509AttestationSigner::kMaxCertB64Size]{};
    size_t dev_cert_b64_len_ = 0U;
    char inter_cert_b64_[pki_attestation::X509AttestationSigner::kMaxCertB64Size]{};
    size_t inter_cert_b64_len_ = 0U;
    bool config_pending_ = false;

    void lock();
    void unlock();
    void resetCertCharacteristicsToChunkZero();
    void handleConnect();
    void handleDisconnect();
    void handleChallengeWrite(const uint8_t* data, size_t len);
    void handleCertChunkWrite(bool is_device_cert, const uint8_t* data, size_t len);
    void handleConfigWrite(const uint8_t* data, size_t len);
    void syncDirtyCharacteristics();
#endif
};

}  // namespace ble_prov
