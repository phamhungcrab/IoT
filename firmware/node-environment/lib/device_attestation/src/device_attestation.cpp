#include "device_attestation.h"

#include <cstdio>

namespace pki_attestation {
namespace {

constexpr char kBase64Alphabet[] =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

bool isNonEmptyStr(const char* str) {
    return str != nullptr && str[0] != '\0';
}

bool appendChar(char* dst, size_t dst_size, size_t* pos, char c) {
    if (dst == nullptr || pos == nullptr || (*pos + 1U) >= dst_size) {
        return false;
    }
    dst[*pos] = c;
    ++(*pos);
    dst[*pos] = '\0';
    return true;
}

bool appendRaw(char* dst, size_t dst_size, size_t* pos, const char* text) {
    if (text == nullptr) {
        return false;
    }
    for (size_t i = 0U; text[i] != '\0'; ++i) {
        if (!appendChar(dst, dst_size, pos, text[i])) {
            return false;
        }
    }
    return true;
}

bool appendJsonEscapedString(char* dst, size_t dst_size, size_t* pos, const char* value) {
    if (value == nullptr || !appendChar(dst, dst_size, pos, '"')) {
        return false;
    }
    for (size_t i = 0U; value[i] != '\0'; ++i) {
        const unsigned char c = static_cast<unsigned char>(value[i]);
        switch (c) {
            case '"':
                if (!appendRaw(dst, dst_size, pos, "\\\"")) return false;
                break;
            case '\\':
                if (!appendRaw(dst, dst_size, pos, "\\\\")) return false;
                break;
            case '\b':
                if (!appendRaw(dst, dst_size, pos, "\\b")) return false;
                break;
            case '\f':
                if (!appendRaw(dst, dst_size, pos, "\\f")) return false;
                break;
            case '\n':
                if (!appendRaw(dst, dst_size, pos, "\\n")) return false;
                break;
            case '\r':
                if (!appendRaw(dst, dst_size, pos, "\\r")) return false;
                break;
            case '\t':
                if (!appendRaw(dst, dst_size, pos, "\\t")) return false;
                break;
            default:
                if (c < 0x20U) {
                    char hex_buf[7]{};
                    std::snprintf(hex_buf, sizeof(hex_buf), "\\u%04x", static_cast<unsigned int>(c));
                    if (!appendRaw(dst, dst_size, pos, hex_buf)) return false;
                } else {
                    if (!appendChar(dst, dst_size, pos, static_cast<char>(c))) return false;
                }
                break;
        }
    }
    return appendChar(dst, dst_size, pos, '"');
}

}  // namespace

bool hasValidMaterial(const AttestationMaterialView& material) {
    return isNonEmptyStr(material.serial_number) &&
           isNonEmptyStr(material.model_code) &&
           material.device_cert_der != nullptr && material.device_cert_der_len > 0U &&
           material.intermediate_cert_der != nullptr && material.intermediate_cert_der_len > 0U &&
           material.private_key_pkcs8_der != nullptr && material.private_key_pkcs8_der_len > 0U;
}

size_t base64EncodedBufferSize(size_t raw_len) {
    return ((raw_len + 2U) / 3U) * 4U + 1U;
}

bool base64Encode(const uint8_t* data,
                  size_t len,
                  char* out,
                  size_t out_size,
                  size_t* out_len) {
    if (out == nullptr || out_size == 0U) {
        return false;
    }
    if (len > 0U && data == nullptr) {
        out[0] = '\0';
        return false;
    }

    const size_t required = base64EncodedBufferSize(len);
    if (out_size < required) {
        out[0] = '\0';
        return false;
    }

    size_t write_idx = 0U;
    for (size_t i = 0U; i < len; i += 3U) {
        const uint32_t b0 = data[i];
        const bool has_b1 = (i + 1U) < len;
        const bool has_b2 = (i + 2U) < len;
        const uint32_t b1 = has_b1 ? data[i + 1U] : 0U;
        const uint32_t b2 = has_b2 ? data[i + 2U] : 0U;
        const uint32_t triple = (b0 << 16U) | (b1 << 8U) | b2;

        out[write_idx++] = kBase64Alphabet[(triple >> 18U) & 0x3FU];
        out[write_idx++] = kBase64Alphabet[(triple >> 12U) & 0x3FU];
        out[write_idx++] = has_b1 ? kBase64Alphabet[(triple >> 6U) & 0x3FU] : '=';
        out[write_idx++] = has_b2 ? kBase64Alphabet[triple & 0x3FU] : '=';
    }
    out[write_idx] = '\0';

    if (out_len != nullptr) {
        *out_len = write_idx;
    }
    return true;
}

bool buildAttestationPayloadJson(const char* serial_number,
                                 const char* model_code,
                                 const char* nonce,
                                 const char* device_cert_b64,
                                 const char* intermediate_cert_b64,
                                 const char* signature_b64,
                                 char* out_buf,
                                 size_t out_size,
                                 size_t* out_len) {
    if (out_buf == nullptr || out_size < 2U ||
        !isNonEmptyStr(serial_number) || !isNonEmptyStr(model_code) ||
        !isNonEmptyStr(nonce) || !isNonEmptyStr(device_cert_b64) ||
        !isNonEmptyStr(intermediate_cert_b64) || !isNonEmptyStr(signature_b64)) {
        if (out_buf != nullptr && out_size > 0U) {
            out_buf[0] = '\0';
        }
        return false;
    }

    size_t pos = 0U;
    out_buf[0] = '\0';

    const bool ok =
        appendRaw(out_buf, out_size, &pos, "{\"serial_number\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, serial_number) &&
        appendRaw(out_buf, out_size, &pos, ",\"model_code\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, model_code) &&
        appendRaw(out_buf, out_size, &pos, ",\"nonce\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, nonce) &&
        appendRaw(out_buf, out_size, &pos, ",\"device_cert\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, device_cert_b64) &&
        appendRaw(out_buf, out_size, &pos, ",\"intermediate_cert\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, intermediate_cert_b64) &&
        appendRaw(out_buf, out_size, &pos, ",\"signature\":") &&
        appendJsonEscapedString(out_buf, out_size, &pos, signature_b64) &&
        appendChar(out_buf, out_size, &pos, '}');

    if (!ok) {
        out_buf[0] = '\0';
        return false;
    }

    if (out_len != nullptr) {
        *out_len = pos;
    }
    return true;
}

}  // namespace pki_attestation
