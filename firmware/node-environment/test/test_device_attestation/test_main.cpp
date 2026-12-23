#include <unity.h>

#include <cstring>

#include "device_attestation.h"

namespace {

using pki_attestation::AttestationMaterialView;
using pki_attestation::base64Encode;
using pki_attestation::base64EncodedBufferSize;
using pki_attestation::buildAttestationPayloadJson;
using pki_attestation::hasValidMaterial;

void test_base64_rfc4648_vectors() {
    char out[32]{};
    size_t out_len = 0U;

    TEST_ASSERT_TRUE(base64Encode(nullptr, 0U, out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("", out);
    TEST_ASSERT_EQUAL_UINT(1U, base64EncodedBufferSize(0U));
    TEST_ASSERT_EQUAL_UINT(0U, out_len);

    const uint8_t f[] = {'f'};
    TEST_ASSERT_TRUE(base64Encode(f, sizeof(f), out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("Zg==", out);
    TEST_ASSERT_EQUAL_UINT(4U, out_len);

    const uint8_t fo[] = {'f', 'o'};
    TEST_ASSERT_TRUE(base64Encode(fo, sizeof(fo), out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("Zm8=", out);
    TEST_ASSERT_EQUAL_UINT(4U, out_len);

    const uint8_t foo[] = {'f', 'o', 'o'};
    TEST_ASSERT_TRUE(base64Encode(foo, sizeof(foo), out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("Zm9v", out);
    TEST_ASSERT_EQUAL_UINT(4U, out_len);

    const uint8_t foobar[] = {'f', 'o', 'o', 'b', 'a', 'r'};
    TEST_ASSERT_TRUE(base64Encode(foobar, sizeof(foobar), out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("Zm9vYmFy", out);
    TEST_ASSERT_EQUAL_UINT(8U, out_len);

    const uint8_t binary[] = {0x30U, 0x82U, 0x02U, 0xA4U};
    TEST_ASSERT_TRUE(base64Encode(binary, sizeof(binary), out, sizeof(out), &out_len));
    TEST_ASSERT_EQUAL_STRING("MIICpA==", out);
    TEST_ASSERT_EQUAL_UINT(8U, out_len);
}

void test_base64_rejects_invalid_or_undersized_buffers() {
    const uint8_t sample[] = {0x01U, 0x02U, 0x03U};
    char small[4]{};
    TEST_ASSERT_FALSE(base64Encode(sample, sizeof(sample), small, sizeof(small)));
    TEST_ASSERT_EQUAL_STRING("", small);

    char ok[5]{};
    TEST_ASSERT_TRUE(base64Encode(sample, sizeof(sample), ok, sizeof(ok)));
    TEST_ASSERT_EQUAL_STRING("AQID", ok);

    TEST_ASSERT_FALSE(base64Encode(nullptr, 1U, ok, sizeof(ok)));
    TEST_ASSERT_FALSE(base64Encode(sample, sizeof(sample), nullptr, sizeof(ok)));
}

void test_material_validation() {
    const uint8_t dummy[4] = {0x30U, 0x01U, 0x02U, 0x03U};
    AttestationMaterialView mat{};
    TEST_ASSERT_FALSE(hasValidMaterial(mat));

    mat.serial_number = "node-a";
    mat.model_code = "ENV_NODE_V1";
    mat.device_cert_der = dummy;
    mat.device_cert_der_len = sizeof(dummy);
    mat.intermediate_cert_der = dummy;
    mat.intermediate_cert_der_len = sizeof(dummy);
    mat.private_key_pkcs8_der = dummy;
    mat.private_key_pkcs8_der_len = sizeof(dummy);
    TEST_ASSERT_TRUE(hasValidMaterial(mat));

    mat.private_key_pkcs8_der_len = 0U;
    TEST_ASSERT_FALSE(hasValidMaterial(mat));
}

void test_build_attestation_json_formats_and_escapes() {
    char json[512]{};
    size_t len = 0U;
    TEST_ASSERT_TRUE(buildAttestationPayloadJson("node-a",
                                                 "ENV_NODE_V1",
                                                 "nonce\"123",
                                                 "DEV_B64",
                                                 "INTER_B64",
                                                 "SIG_B64",
                                                 json,
                                                 sizeof(json),
                                                 &len));
    TEST_ASSERT_EQUAL_STRING(
        "{\"serial_number\":\"node-a\","
        "\"model_code\":\"ENV_NODE_V1\","
        "\"nonce\":\"nonce\\\"123\","
        "\"device_cert\":\"DEV_B64\","
        "\"intermediate_cert\":\"INTER_B64\","
        "\"signature\":\"SIG_B64\"}",
        json);
    TEST_ASSERT_EQUAL_UINT(std::strlen(json), len);

    char tiny[32]{};
    TEST_ASSERT_FALSE(buildAttestationPayloadJson(
        "node-a", "ENV_NODE_V1", "n", "d", "i", "s", tiny, sizeof(tiny)));
    TEST_ASSERT_EQUAL_STRING("", tiny);
}

}  // namespace

void setUp(void) {}
void tearDown(void) {}

int main(int, char**) {
    UNITY_BEGIN();
    RUN_TEST(test_base64_rfc4648_vectors);
    RUN_TEST(test_base64_rejects_invalid_or_undersized_buffers);
    RUN_TEST(test_material_validation);
    RUN_TEST(test_build_attestation_json_formats_and_escapes);
    return UNITY_END();
}
