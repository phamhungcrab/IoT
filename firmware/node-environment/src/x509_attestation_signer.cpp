#include "x509_attestation_signer.h"

#include <cstring>
#include <memory>
#include <new>

#include <mbedtls/ctr_drbg.h>
#include <mbedtls/entropy.h>
#include <mbedtls/md.h>
#include <mbedtls/pk.h>
#include <mbedtls/version.h>
#include <mbedtls/x509_crt.h>

#if __has_include("device_pki_provision.h")
#include "device_pki_provision.h"
#define HAS_DEVICE_PKI_PROVISION 1
#else
#define HAS_DEVICE_PKI_PROVISION 0
#endif

namespace pki_attestation {
namespace {

struct MbedtlsSigningContexts {
    mbedtls_entropy_context entropy{};
    mbedtls_ctr_drbg_context ctr_drbg{};
    mbedtls_pk_context pk{};

    MbedtlsSigningContexts() {
        mbedtls_entropy_init(&entropy);
        mbedtls_ctr_drbg_init(&ctr_drbg);
        mbedtls_pk_init(&pk);
    }

    ~MbedtlsSigningContexts() {
        mbedtls_pk_free(&pk);
        mbedtls_ctr_drbg_free(&ctr_drbg);
        mbedtls_entropy_free(&entropy);
    }

    MbedtlsSigningContexts(const MbedtlsSigningContexts&) = delete;
    MbedtlsSigningContexts& operator=(const MbedtlsSigningContexts&) = delete;
};

struct MbedtlsCertContext {
    mbedtls_x509_crt cert{};

    MbedtlsCertContext() { mbedtls_x509_crt_init(&cert); }
    ~MbedtlsCertContext() { mbedtls_x509_crt_free(&cert); }

    MbedtlsCertContext(const MbedtlsCertContext&) = delete;
    MbedtlsCertContext& operator=(const MbedtlsCertContext&) = delete;
};

}  // namespace

const AttestationMaterialView& X509AttestationSigner::material() const {
#if HAS_DEVICE_PKI_PROVISION
    static const AttestationMaterialView kView{
        device_pki::kDeviceSerialNumber,
        device_pki::kDeviceModelCode,
        device_pki::kDeviceCertSerialHex,
        device_pki::kDeviceCertDer,
        device_pki::kDeviceCertDerLen,
        device_pki::kIntermediateCaCertDer,
        device_pki::kIntermediateCaCertDerLen,
        device_pki::kDevicePrivateKeyPkcs8Der,
        device_pki::kDevicePrivateKeyPkcs8DerLen,
    };
#else
    static const AttestationMaterialView kView{};
#endif
    return kView;
}

bool X509AttestationSigner::isProvisioned() const {
    return hasValidMaterial(material());
}

bool X509AttestationSigner::encodeDeviceCertBase64(char* out,
                                                   size_t out_size,
                                                   size_t* out_len) const {
    const AttestationMaterialView& mat = material();
    if (!hasValidMaterial(mat)) {
        if (out != nullptr && out_size > 0U) {
            out[0] = '\0';
        }
        return false;
    }
    return base64Encode(mat.device_cert_der, mat.device_cert_der_len, out, out_size, out_len);
}

bool X509AttestationSigner::encodeIntermediateCertBase64(char* out,
                                                         size_t out_size,
                                                         size_t* out_len) const {
    const AttestationMaterialView& mat = material();
    if (!hasValidMaterial(mat)) {
        if (out != nullptr && out_size > 0U) {
            out[0] = '\0';
        }
        return false;
    }
    return base64Encode(
        mat.intermediate_cert_der, mat.intermediate_cert_der_len, out, out_size, out_len);
}

bool X509AttestationSigner::verifyWithDeviceCert(const uint8_t* sha256_hash,
                                                 size_t hash_len,
                                                 const uint8_t* sig_der,
                                                 size_t sig_len) {
    const AttestationMaterialView& mat = material();
    if (!hasValidMaterial(mat)) {
        return false;
    }

    MbedtlsCertContext cert_ctx;
    int ret = mbedtls_x509_crt_parse_der(
        &cert_ctx.cert, mat.device_cert_der, mat.device_cert_der_len);
    if (ret != 0) {
        last_mbedtls_err_ = ret;
        return false;
    }

    ret = mbedtls_pk_verify(
        &cert_ctx.cert.pk, MBEDTLS_MD_SHA256, sha256_hash, hash_len, sig_der, sig_len);
    if (ret != 0) {
        last_mbedtls_err_ = ret;
        return false;
    }
    return true;
}

bool X509AttestationSigner::signNonceBase64(const char* nonce,
                                            char* out_sig_b64,
                                            size_t out_sig_size,
                                            bool* out_self_verified) {
    last_mbedtls_err_ = 0;
    if (out_self_verified != nullptr) {
        *out_self_verified = false;
    }
    if (out_sig_b64 == nullptr || out_sig_size == 0U) {
        return false;
    }
    out_sig_b64[0] = '\0';

    const AttestationMaterialView& mat = material();
    if (!hasValidMaterial(mat) || nonce == nullptr || nonce[0] == '\0') {
        return false;
    }

    uint8_t hash[32]{};
    const mbedtls_md_info_t* md_info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if (md_info == nullptr) {
        return false;
    }
    int ret = mbedtls_md(
        md_info, reinterpret_cast<const uint8_t*>(nonce), std::strlen(nonce), hash);
    if (ret != 0) {
        last_mbedtls_err_ = ret;
        return false;
    }

    MbedtlsSigningContexts ctx;
    static constexpr const char kPers[] = "smarthome_esp32_x509_pop";
    ret = mbedtls_ctr_drbg_seed(&ctx.ctr_drbg,
                                mbedtls_entropy_func,
                                &ctx.entropy,
                                reinterpret_cast<const uint8_t*>(kPers),
                                sizeof(kPers) - 1U);
    if (ret != 0) {
        last_mbedtls_err_ = ret;
        return false;
    }

#if defined(MBEDTLS_VERSION_MAJOR) && (MBEDTLS_VERSION_MAJOR >= 3)
    ret = mbedtls_pk_parse_key(&ctx.pk,
                               mat.private_key_pkcs8_der,
                               mat.private_key_pkcs8_der_len,
                               nullptr,
                               0U,
                               mbedtls_ctr_drbg_random,
                               &ctx.ctr_drbg);
#else
    ret = mbedtls_pk_parse_key(&ctx.pk,
                               mat.private_key_pkcs8_der,
                               mat.private_key_pkcs8_der_len,
                               nullptr,
                               0U);
#endif
    if (ret != 0) {
        last_mbedtls_err_ = ret;
        return false;
    }

    uint8_t sig_der[128]{};
    size_t sig_len = 0U;
#if defined(MBEDTLS_VERSION_MAJOR) && (MBEDTLS_VERSION_MAJOR >= 3)
    ret = mbedtls_pk_sign(&ctx.pk,
                          MBEDTLS_MD_SHA256,
                          hash,
                          sizeof(hash),
                          sig_der,
                          sizeof(sig_der),
                          &sig_len,
                          mbedtls_ctr_drbg_random,
                          &ctx.ctr_drbg);
#else
    ret = mbedtls_pk_sign(&ctx.pk,
                          MBEDTLS_MD_SHA256,
                          hash,
                          sizeof(hash),
                          sig_der,
                          &sig_len,
                          mbedtls_ctr_drbg_random,
                          &ctx.ctr_drbg);
#endif
    if (ret != 0 || sig_len == 0U) {
        last_mbedtls_err_ = ret;
        return false;
    }

    if (out_self_verified != nullptr) {
        *out_self_verified = verifyWithDeviceCert(hash, sizeof(hash), sig_der, sig_len);
    }

    return base64Encode(sig_der, sig_len, out_sig_b64, out_sig_size);
}

bool X509AttestationSigner::buildAttestationJson(const char* nonce,
                                                 char* out_json,
                                                 size_t out_json_size,
                                                 bool* out_self_verified) {
    if (out_json == nullptr || out_json_size == 0U) {
        return false;
    }
    out_json[0] = '\0';

    const AttestationMaterialView& mat = material();
    if (!hasValidMaterial(mat) || nonce == nullptr || nonce[0] == '\0') {
        return false;
    }

    std::unique_ptr<char[]> dev_cert_b64(new (std::nothrow) char[kMaxCertB64Size]);
    std::unique_ptr<char[]> inter_cert_b64(new (std::nothrow) char[kMaxCertB64Size]);
    std::unique_ptr<char[]> sig_b64(new (std::nothrow) char[kMaxSignatureB64Size]);
    if (!dev_cert_b64 || !inter_cert_b64 || !sig_b64) {
        return false;
    }

    if (!encodeDeviceCertBase64(dev_cert_b64.get(), kMaxCertB64Size) ||
        !encodeIntermediateCertBase64(inter_cert_b64.get(), kMaxCertB64Size) ||
        !signNonceBase64(nonce, sig_b64.get(), kMaxSignatureB64Size, out_self_verified)) {
        return false;
    }

    return buildAttestationPayloadJson(mat.serial_number,
                                       mat.model_code,
                                       nonce,
                                       dev_cert_b64.get(),
                                       inter_cert_b64.get(),
                                       sig_b64.get(),
                                       out_json,
                                       out_json_size);
}

}  // namespace pki_attestation
