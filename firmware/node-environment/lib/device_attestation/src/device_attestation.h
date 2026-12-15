#pragma once

#include <cstddef>
#include <cstdint>

namespace pki_attestation {

struct AttestationMaterialView {
    const char* serial_number = nullptr;
    const char* model_code = nullptr;
    const char* cert_serial_hex = nullptr;
    const uint8_t* device_cert_der = nullptr;
    size_t device_cert_der_len = 0U;
    const uint8_t* intermediate_cert_der = nullptr;
    size_t intermediate_cert_der_len = 0U;
    const uint8_t* private_key_pkcs8_der = nullptr;
    size_t private_key_pkcs8_der_len = 0U;
};

// Returns true when serial/model, certs, and private key are non-empty.
bool hasValidMaterial(const AttestationMaterialView& material);

// Returns exact output buffer size (including trailing NUL) required for base64Encode.
size_t base64EncodedBufferSize(size_t raw_len);

// Encodes raw bytes to standard RFC 4648 Base64 with '=' padding and trailing NUL.
bool base64Encode(const uint8_t* data,
                  size_t len,
                  char* out,
                  size_t out_size,
                  size_t* out_len = nullptr);

// Builds JSON attestation payload with escaped fields for backend /register-x509 testing or BLE handoff.
bool buildAttestationPayloadJson(const char* serial_number,
                                 const char* model_code,
                                 const char* nonce,
                                 const char* device_cert_b64,
                                 const char* intermediate_cert_b64,
                                 const char* signature_b64,
                                 char* out_buf,
                                 size_t out_size,
                                 size_t* out_len = nullptr);

}  // namespace pki_attestation
