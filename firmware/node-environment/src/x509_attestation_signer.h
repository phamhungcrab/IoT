#pragma once

#include <cstddef>
#include <cstdint>

#include "device_attestation.h"

namespace pki_attestation {

class X509AttestationSigner {
public:
    static constexpr size_t kMaxCertB64Size = 1024U;
    static constexpr size_t kMaxSignatureB64Size = 160U;
    static constexpr size_t kRecommendedJsonBufSize = 2560U;

    const AttestationMaterialView& material() const;
    bool isProvisioned() const;

    bool encodeDeviceCertBase64(char* out, size_t out_size, size_t* out_len = nullptr) const;
    bool encodeIntermediateCertBase64(char* out, size_t out_size, size_t* out_len = nullptr) const;

    // Signs UTF-8 bytes of nonce with ECDSA P-256 + SHA-256 (ASN.1 DER -> Base64).
    // If out_self_verified != nullptr, verifies the signature against kDeviceCertDer's public key.
    bool signNonceBase64(const char* nonce,
                         char* out_sig_b64,
                         size_t out_sig_size,
                         bool* out_self_verified = nullptr);

    // Convenience helper for Serial/BLE testing: signs nonce and builds complete JSON payload.
    bool buildAttestationJson(const char* nonce,
                              char* out_json,
                              size_t out_json_size,
                              bool* out_self_verified = nullptr);

    int lastMbedtlsError() const { return last_mbedtls_err_; }

private:
    int last_mbedtls_err_ = 0;

    bool verifyWithDeviceCert(const uint8_t* sha256_hash,
                              size_t hash_len,
                              const uint8_t* sig_der,
                              size_t sig_len);
};

}  // namespace pki_attestation
