package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.utils.RpcManifestValidator;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RpcManifestValidatorTest {

    private RpcManifestValidator validator;

    @BeforeEach
    void setUp() {
        SmarthomeProperties properties = new SmarthomeProperties();
        validator = new RpcManifestValidator(JsonMapper.builder().build(), properties);
    }

    @Test
    void validateAndHash_BothExampleManifestsPass() throws Exception {
        byte[] envBytes = readExample("env-node-v1.rpc-manifest.json");
        var envResult = validator.validateAndHash(envBytes);
        assertEquals("ENV_NODE_V1", envResult.manifest().identity().modelCode());
        assertEquals("ENVIRONMENT", envResult.manifest().identity().deviceType());
        assertEquals("1.0.0", envResult.manifest().identity().firmwareVersion());
        assertEquals(64, envResult.manifestHash().length());
        assertFalse(envResult.canonicalMap().containsKey("$schema"));

        byte[] secBytes = readExample("sec-node-v1.rpc-manifest.json");
        var secResult = validator.validateAndHash(secBytes);
        assertEquals("SEC_NODE_V1", secResult.manifest().identity().modelCode());
        assertEquals("SECURITY", secResult.manifest().identity().deviceType());
        assertEquals("1.0.0", secResult.manifest().identity().firmwareVersion());
        assertEquals(64, secResult.manifestHash().length());
        assertFalse(secResult.canonicalMap().containsKey("$schema"));
    }

    @Test
    void validateAndHash_CanonicalHashIsInvariantToKeyOrderAndWhitespace() {
        String a = """
                {
                  "schema_version": "1.0",
                  "identity": { "model_code": "ENV_NODE_V1", "device_type": "ENVIRONMENT", "firmware_title": "env", "firmware_version": "1.0.0" },
                  "ota_policy": { "mode": "THINGSBOARD_NATIVE", "checksum_algorithm": "SHA256" },
                  "data_sources": { "telemetry": { "lamp_on": { "type": "bool" } } },
                  "rpc_methods": [{ "method": "setLamp", "visibility": "public", "direction": "two_way", "min_role": "MEMBER", "timeout_ms": 1800, "params_schema": { "type": "object", "properties": { "enabled": { "type": "boolean" } } } }],
                  "sdui": { "version": 1, "sections": [{ "id": "s1", "title": "S1", "components": [{ "id": "c1", "type": "switch", "label": "Lamp", "binding": "telemetry.lamp_on", "rpc_method": "setLamp", "param_key": "enabled" }] }] }
                }
                """;
        String b = """
                {"$schema":"../rpc-manifest.schema.json","sdui":{"sections":[{"components":[{"param_key":"enabled","rpc_method":"setLamp","binding":"telemetry.lamp_on","label":"Lamp","type":"switch","id":"c1"}],"title":"S1","id":"s1"}],"version":1},"rpc_methods":[{"params_schema":{"properties":{"enabled":{"type":"boolean"}},"type":"object"},"timeout_ms":1800,"min_role":"MEMBER","direction":"two_way","visibility":"public","method":"setLamp"}],"data_sources":{"telemetry":{"lamp_on":{"type":"bool"}}},"ota_policy":{"checksum_algorithm":"SHA256","mode":"THINGSBOARD_NATIVE"},"identity":{"firmware_version":"1.0.0","firmware_title":"env","device_type":"ENVIRONMENT","model_code":"ENV_NODE_V1"},"schema_version":"1.0"}
                """;

        var resA = validator.validateAndHash(a.getBytes(StandardCharsets.UTF_8));
        var resB = validator.validateAndHash(b.getBytes(StandardCharsets.UTF_8));
        assertEquals(resA.manifestHash(), resB.manifestHash());
    }

    @Test
    void validateAndHash_RejectsInvalidSemverUnknownModelAndTypeMismatch() {
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(
                baseManifest("ENV_NODE_V1", "ENVIRONMENT", "v1.0", "display", "telemetry.lamp_on", "setLamp", "enabled")
        ));
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(
                baseManifest("UNKNOWN_MODEL", "ENVIRONMENT", "1.0.0", "display", "telemetry.lamp_on", "setLamp", "enabled")
        ));
        BadRequestException mismatch = assertThrows(BadRequestException.class, () -> validator.validateAndHash(
                baseManifest("ENV_NODE_V1", "SECURITY", "1.0.0", "display", "telemetry.lamp_on", "setLamp", "enabled")
        ));
        assertEquals("ota.error.device_type_mismatch", mismatch.getMessage());
    }

    @Test
    void validateAndHash_RejectsBrokenSduiReferencesAndInternalRpcExposure() {
        // Broken binding
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(
                baseManifest("ENV_NODE_V1", "ENVIRONMENT", "1.0.0", "display", "telemetry.non_existent", "setLamp", "enabled")
        ));
        // Unknown component type
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(
                baseManifest("ENV_NODE_V1", "ENVIRONMENT", "1.0.0", "material_chip", "telemetry.lamp_on", "setLamp", "enabled")
        ));
        // Internal RPC referenced by button
        String internalRpcJson = """
                {
                  "schema_version": "1.0",
                  "identity": { "model_code": "ENV_NODE_V1", "device_type": "ENVIRONMENT", "firmware_title": "env", "firmware_version": "1.0.0" },
                  "ota_policy": { "mode": "THINGSBOARD_NATIVE", "checksum_algorithm": "SHA256" },
                  "data_sources": { "telemetry": { "lamp_on": { "type": "bool" } } },
                  "rpc_methods": [{ "method": "getState", "visibility": "internal", "direction": "two_way", "min_role": "MEMBER", "timeout_ms": 1800, "params_schema": { "type": "object" } }],
                  "sdui": { "version": 1, "sections": [{ "id": "s1", "title": "S1", "components": [{ "id": "b1", "type": "button", "label": "Get", "rpc_method": "getState" }] }] }
                }
                """;
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(internalRpcJson.getBytes(StandardCharsets.UTF_8)));

        // Slider with min >= max
        String badSliderJson = """
                {
                  "schema_version": "1.0",
                  "identity": { "model_code": "SEC_NODE_V1", "device_type": "SECURITY", "firmware_title": "sec", "firmware_version": "1.0.0" },
                  "ota_policy": { "mode": "THINGSBOARD_NATIVE", "checksum_algorithm": "SHA256" },
                  "data_sources": { "telemetry": { "servo_angle": { "type": "int" } } },
                  "rpc_methods": [{ "method": "setServoAngle", "visibility": "public", "direction": "two_way", "min_role": "MEMBER", "timeout_ms": 1800, "params_schema": { "type": "object", "properties": { "angle": { "type": "integer", "minimum": 0, "maximum": 90 } } } }],
                  "sdui": { "version": 1, "sections": [{ "id": "s1", "title": "S1", "components": [{ "id": "sl1", "type": "slider", "label": "Servo", "binding": "telemetry.servo_angle", "rpc_method": "setServoAngle", "param_key": "angle", "min": 90, "max": 0, "step": 5 }] }] }
                }
                """;
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(badSliderJson.getBytes(StandardCharsets.UTF_8)));

        // Form field referencing unknown param_key
        String badFormJson = """
                {
                  "schema_version": "1.0",
                  "identity": { "model_code": "ENV_NODE_V1", "device_type": "ENVIRONMENT", "firmware_title": "env", "firmware_version": "1.0.0" },
                  "ota_policy": { "mode": "THINGSBOARD_NATIVE", "checksum_algorithm": "SHA256" },
                  "data_sources": { "telemetry": { "lamp_on": { "type": "bool" } } },
                  "rpc_methods": [{ "method": "setThresholds", "visibility": "public", "direction": "two_way", "min_role": "ADMIN", "timeout_ms": 1800, "params_schema": { "type": "object", "properties": { "light_on_lux": { "type": "number" } } } }],
                  "sdui": { "version": 1, "sections": [{ "id": "s1", "title": "S1", "components": [{ "id": "f1", "type": "form", "label": "Form", "rpc_method": "setThresholds", "fields": [{ "param_key": "missing_param", "input_type": "number", "label": "X" }] }] }] }
                }
                """;
        assertThrows(BadRequestException.class, () -> validator.validateAndHash(badFormJson.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void validateAndHash_RejectsInvalidJsonSyntax() {
        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                validator.validateAndHash("{not-json".getBytes(StandardCharsets.UTF_8))
        );
        assertEquals("ota.error.manifest_invalid_json", ex.getMessage());
    }

    private static byte[] readExample(String filename) throws Exception {
        Path p1 = Path.of("../docs/schemas/examples", filename);
        if (Files.exists(p1)) {
            return Files.readAllBytes(p1);
        }
        Path p2 = Path.of("../../docs/schemas/examples", filename);
        assertTrue(Files.exists(p2), "Could not locate example manifest: " + filename);
        byte[] bytes = Files.readAllBytes(p2);
        assertNotNull(bytes);
        return bytes;
    }

    private static byte[] baseManifest(
            String modelCode,
            String deviceType,
            String version,
            String compType,
            String binding,
            String rpcMethod,
            String paramKey
    ) {
        return """
                {
                  "schema_version": "1.0",
                  "identity": { "model_code": "%s", "device_type": "%s", "firmware_title": "fw", "firmware_version": "%s" },
                  "ota_policy": { "mode": "THINGSBOARD_NATIVE", "checksum_algorithm": "SHA256" },
                  "data_sources": { "telemetry": { "lamp_on": { "type": "bool" } } },
                  "rpc_methods": [{ "method": "%s", "visibility": "public", "direction": "two_way", "min_role": "MEMBER", "timeout_ms": 1800, "params_schema": { "type": "object", "properties": { "%s": { "type": "boolean" } } } }],
                  "sdui": { "version": 1, "sections": [{ "id": "s1", "title": "S1", "components": [{ "id": "c1", "type": "%s", "label": "Lamp", "binding": "%s", "rpc_method": "%s", "param_key": "%s" }] }] }
                }
                """.formatted(modelCode, deviceType, version, rpcMethod, paramKey, compType, binding, rpcMethod, paramKey)
                .getBytes(StandardCharsets.UTF_8);
    }
}
