package vn.edu.hust.smarthome.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.CrossFieldRuleSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.DataSourcesSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.FieldSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.FormFieldSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.IdentitySpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.OtaPolicySpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.ParamPropertySpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.ParamsSchemaSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.RpcMethodSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.SduiComponentSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.SduiSectionSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.SduiSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.SelectOptionSpec;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class RpcManifestValidator {

    private static final String SUPPORTED_SCHEMA_VERSION = "1.0";
    private static final int SUPPORTED_SDUI_VERSION = 1;
    private static final String OTA_MODE_NATIVE = "THINGSBOARD_NATIVE";
    private static final String CHECKSUM_SHA256 = "SHA256";

    private static final Pattern MODEL_CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{3,64}$");
    private static final Pattern SEMVER_PATTERN = Pattern.compile(
            "^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-[0-9A-Za-z.-]+)?(?:\\+[0-9A-Za-z.-]+)?$"
    );
    private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{1,63}$");
    private static final Pattern BINDING_PATTERN = Pattern.compile(
            "^(telemetry|attributes\\.client|attributes\\.shared)\\.([a-zA-Z0-9_]+)$"
    );

    private static final Set<String> VALID_FIELD_TYPES = Set.of("float", "int", "bool", "enum", "string");
    private static final Set<String> VALID_VISIBILITIES = Set.of("public", "internal");
    private static final Set<String> VALID_DIRECTIONS = Set.of("two_way", "one_way");
    private static final Set<String> VALID_ROLES = Set.of("MEMBER", "ADMIN");
    private static final Set<String> VALID_PARAM_TYPES = Set.of("boolean", "integer", "number", "string");
    private static final Set<String> VALID_CROSS_OPS = Set.of("lt", "lte", "gt", "gte", "eq", "neq");
    private static final Set<String> VALID_COMPONENT_TYPES = Set.of("display", "switch", "select", "slider", "button", "form");
    private static final Set<String> VALID_INPUT_TYPES = Set.of("number", "integer", "text", "boolean", "select");

    private final JsonMapper jsonMapper;
    private final SmarthomeProperties properties;

    public record ValidatedManifest(
            RpcManifest manifest,
            Map<String, Object> canonicalMap,
            String manifestHash
    ) {
    }

    public ValidatedManifest validateAndHash(byte[] rawManifestBytes) {
        if (rawManifestBytes == null || rawManifestBytes.length == 0) {
            throw new BadRequestException("ota.error.manifest_file_required");
        }

        RpcManifest manifest;
        JsonNode rootNode;
        try {
            String rawJson = new String(rawManifestBytes, StandardCharsets.UTF_8);
            rootNode = jsonMapper.readTree(rawJson);
            if (rootNode == null || !rootNode.isObject()) {
                throw new BadRequestException("ota.error.manifest_invalid_json", "root must be a JSON object");
            }
            manifest = jsonMapper.treeToValue(rootNode, RpcManifest.class);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("ota.error.manifest_invalid_json", ex.getMessage());
        }

        validateSchemaVersion(manifest.schemaVersion());
        validateIdentity(manifest.identity());
        validateOtaPolicy(manifest.otaPolicy());
        validateDataSources(manifest.dataSources());
        Map<String, RpcMethodSpec> methodsByName = validateRpcMethods(manifest.rpcMethods());
        validateSdui(manifest.sdui(), manifest.dataSources(), methodsByName);

        Object canonicalObj = canonicalizeNode(rootNode, true);
        if (!(canonicalObj instanceof Map<?, ?> rawMap)) {
            throw new BadRequestException("ota.error.manifest_invalid_json", "root must be a JSON object");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> canonicalMap = (Map<String, Object>) rawMap;
        String canonicalJson = jsonMapper.writeValueAsString(canonicalMap);
        String manifestHash = sha256Hex(canonicalJson.getBytes(StandardCharsets.UTF_8));

        return new ValidatedManifest(manifest, canonicalMap, manifestHash);
    }

    private void validateSchemaVersion(String schemaVersion) {
        if (!SUPPORTED_SCHEMA_VERSION.equals(schemaVersion)) {
            throw fail("schema_version must be '" + SUPPORTED_SCHEMA_VERSION + "'");
        }
    }

    private void validateIdentity(IdentitySpec identity) {
        if (identity == null) {
            throw fail("identity is required");
        }
        if (isBlank(identity.modelCode()) || !MODEL_CODE_PATTERN.matcher(identity.modelCode()).matches()) {
            throw fail("identity.model_code must match ^[A-Z0-9_]{3,64}$");
        }

        SmarthomeProperties.Pki.ModelSpec modelSpec = properties.getPki().getAllowedModels().get(identity.modelCode());
        if (modelSpec == null) {
            throw new BadRequestException("pki.error.unsupported_model_code", identity.modelCode());
        }

        if (isBlank(identity.deviceType())) {
            throw fail("identity.device_type is required");
        }
        DeviceType parsedDeviceType;
        try {
            parsedDeviceType = DeviceType.valueOf(identity.deviceType());
        } catch (IllegalArgumentException ex) {
            throw fail("identity.device_type must be one of ENVIRONMENT, SECURITY, OTHER");
        }
        if (parsedDeviceType != modelSpec.getDeviceType()) {
            throw new BadRequestException(
                    "ota.error.device_type_mismatch",
                    identity.deviceType(),
                    identity.modelCode(),
                    modelSpec.getDeviceType().name()
            );
        }

        if (isBlank(identity.firmwareTitle()) || identity.firmwareTitle().length() > 120) {
            throw fail("identity.firmware_title must be 1..120 characters");
        }
        if (isBlank(identity.firmwareVersion()) || !SEMVER_PATTERN.matcher(identity.firmwareVersion()).matches()) {
            throw fail("identity.firmware_version must be a valid SemVer string");
        }
        if (identity.hardwareConstraints() != null
                && identity.hardwareConstraints().maxMqttPacketBytes() != null
                && identity.hardwareConstraints().maxMqttPacketBytes() < 128) {
            throw fail("identity.hardware_constraints.max_mqtt_packet_bytes must be >= 128");
        }
    }

    private void validateOtaPolicy(OtaPolicySpec otaPolicy) {
        if (otaPolicy == null) {
            throw fail("ota_policy is required");
        }
        if (!OTA_MODE_NATIVE.equals(otaPolicy.mode())) {
            throw fail("ota_policy.mode must be '" + OTA_MODE_NATIVE + "'");
        }
        if (!CHECKSUM_SHA256.equals(otaPolicy.checksumAlgorithm())) {
            throw fail("ota_policy.checksum_algorithm must be '" + CHECKSUM_SHA256 + "'");
        }
    }

    private void validateDataSources(DataSourcesSpec dataSources) {
        if (dataSources == null || dataSources.telemetry() == null) {
            throw fail("data_sources.telemetry is required");
        }
        validateFieldMap("data_sources.telemetry", dataSources.telemetry(), dataSources.telemetry().keySet());
        if (dataSources.attributes() != null) {
            if (dataSources.attributes().client() != null) {
                validateFieldMap("data_sources.attributes.client", dataSources.attributes().client(), Set.of());
            }
            if (dataSources.attributes().shared() != null) {
                validateFieldMap("data_sources.attributes.shared", dataSources.attributes().shared(), Set.of());
            }
        }
    }

    private void validateFieldMap(String prefix, Map<String, FieldSpec> fields, Set<String> telemetryKeys) {
        for (Map.Entry<String, FieldSpec> entry : fields.entrySet()) {
            String key = entry.getKey();
            FieldSpec spec = entry.getValue();
            if (spec == null || isBlank(spec.type()) || !VALID_FIELD_TYPES.contains(spec.type())) {
                throw fail(prefix + "." + key + ".type must be one of " + VALID_FIELD_TYPES);
            }
            if (spec.precision() != null && (spec.precision() < 0 || spec.precision() > 6)) {
                throw fail(prefix + "." + key + ".precision must be between 0 and 6");
            }
            if ("enum".equals(spec.type()) && (spec.enumValues() == null || spec.enumValues().isEmpty())) {
                throw fail(prefix + "." + key + ".enum_values must be non-empty for enum fields");
            }
            if (spec.min() != null && spec.max() != null && spec.min() > spec.max()) {
                throw fail(prefix + "." + key + ".min must be <= max");
            }
            if (!isBlank(spec.fallbackKey()) && !telemetryKeys.contains(spec.fallbackKey())) {
                throw fail(prefix + "." + key + ".fallback_key '" + spec.fallbackKey() + "' does not exist in telemetry");
            }
        }
    }

    private Map<String, RpcMethodSpec> validateRpcMethods(List<RpcMethodSpec> rpcMethods) {
        if (rpcMethods == null || rpcMethods.isEmpty()) {
            throw fail("rpc_methods must contain at least one method");
        }

        Map<String, RpcMethodSpec> methodsByName = new HashMap<>();
        Set<String> claimedNames = new HashSet<>();

        for (RpcMethodSpec method : rpcMethods) {
            if (method == null || isBlank(method.method()) || !METHOD_NAME_PATTERN.matcher(method.method()).matches()) {
                throw fail("rpc_methods[].method is invalid");
            }
            if (!claimedNames.add(method.method())) {
                throw fail("duplicate RPC method or alias: '" + method.method() + "'");
            }
            if (method.aliases() != null) {
                for (String alias : method.aliases()) {
                    if (isBlank(alias) || !METHOD_NAME_PATTERN.matcher(alias).matches()) {
                        throw fail("rpc_methods['" + method.method() + "'] has invalid alias");
                    }
                    if (!claimedNames.add(alias)) {
                        throw fail("duplicate RPC method or alias: '" + alias + "'");
                    }
                }
            }
            if (isBlank(method.visibility()) || !VALID_VISIBILITIES.contains(method.visibility())) {
                throw fail("rpc_methods['" + method.method() + "'].visibility must be public or internal");
            }
            if (isBlank(method.direction()) || !VALID_DIRECTIONS.contains(method.direction())) {
                throw fail("rpc_methods['" + method.method() + "'].direction must be two_way or one_way");
            }
            if (isBlank(method.minRole()) || !VALID_ROLES.contains(method.minRole())) {
                throw fail("rpc_methods['" + method.method() + "'].min_role must be MEMBER or ADMIN");
            }
            if (method.timeoutMs() == null || method.timeoutMs() < 100 || method.timeoutMs() > 10_000) {
                throw fail("rpc_methods['" + method.method() + "'].timeout_ms must be in 100..10000");
            }

            ParamsSchemaSpec paramsSchema = method.paramsSchema();
            if (paramsSchema == null || !"object".equals(paramsSchema.type())) {
                throw fail("rpc_methods['" + method.method() + "'].params_schema.type must be 'object'");
            }
            Map<String, ParamPropertySpec> props = paramsSchema.properties() != null
                    ? paramsSchema.properties()
                    : Map.of();
            for (Map.Entry<String, ParamPropertySpec> p : props.entrySet()) {
                ParamPropertySpec prop = p.getValue();
                if (prop == null || isBlank(prop.type()) || !VALID_PARAM_TYPES.contains(prop.type())) {
                    throw fail("rpc_methods['" + method.method() + "'].params_schema.properties." + p.getKey() + ".type is invalid");
                }
                if (prop.minimum() != null && prop.maximum() != null && prop.minimum() > prop.maximum()) {
                    throw fail("rpc_methods['" + method.method() + "'].params_schema.properties." + p.getKey() + " has minimum > maximum");
                }
            }
            if (paramsSchema.required() != null) {
                for (String req : paramsSchema.required()) {
                    if (!props.containsKey(req)) {
                        throw fail("rpc_methods['" + method.method() + "'].params_schema.required references unknown property '" + req + "'");
                    }
                }
            }

            if (method.crossFieldRules() != null) {
                for (CrossFieldRuleSpec rule : method.crossFieldRules()) {
                    if (rule == null || isBlank(rule.ruleId()) || isBlank(rule.message())) {
                        throw fail("rpc_methods['" + method.method() + "'] has incomplete cross_field_rule");
                    }
                    if (isBlank(rule.op()) || !VALID_CROSS_OPS.contains(rule.op())) {
                        throw fail("cross_field_rule '" + rule.ruleId() + "' has invalid op '" + rule.op() + "'");
                    }
                    if (!props.containsKey(rule.leftField()) || !props.containsKey(rule.rightField())) {
                        throw fail("cross_field_rule '" + rule.ruleId() + "' references unknown parameter field");
                    }
                }
            }

            methodsByName.put(method.method(), method);
        }

        return methodsByName;
    }

    private void validateSdui(
            SduiSpec sdui,
            DataSourcesSpec dataSources,
            Map<String, RpcMethodSpec> methodsByName
    ) {
        if (sdui == null || sdui.version() == null || sdui.version() != SUPPORTED_SDUI_VERSION) {
            throw fail("sdui.version must be " + SUPPORTED_SDUI_VERSION);
        }
        if (sdui.sections() == null || sdui.sections().isEmpty()) {
            throw fail("sdui.sections must contain at least one section");
        }

        Set<String> sectionIds = new HashSet<>();
        Set<String> componentIds = new HashSet<>();

        for (SduiSectionSpec section : sdui.sections()) {
            if (section == null || isBlank(section.id()) || isBlank(section.title())) {
                throw fail("sdui.sections[] requires id and title");
            }
            if (!sectionIds.add(section.id())) {
                throw fail("duplicate sdui section id: '" + section.id() + "'");
            }
            if (section.minRole() != null && !VALID_ROLES.contains(section.minRole())) {
                throw fail("sdui section '" + section.id() + "'.min_role must be MEMBER or ADMIN");
            }
            if (section.components() == null || section.components().isEmpty()) {
                throw fail("sdui section '" + section.id() + "' must contain at least one component");
            }

            for (SduiComponentSpec comp : section.components()) {
                if (comp == null || isBlank(comp.id()) || isBlank(comp.label())) {
                    throw fail("sdui component in section '" + section.id() + "' requires id and label");
                }
                if (!componentIds.add(comp.id())) {
                    throw fail("duplicate sdui component id: '" + comp.id() + "'");
                }
                if (isBlank(comp.type()) || !VALID_COMPONENT_TYPES.contains(comp.type())) {
                    throw fail("sdui component '" + comp.id() + "'.type must be one of " + VALID_COMPONENT_TYPES);
                }

                validateComponent(comp, dataSources, methodsByName);
            }
        }
    }

    private void validateComponent(
            SduiComponentSpec comp,
            DataSourcesSpec dataSources,
            Map<String, RpcMethodSpec> methodsByName
    ) {
        String id = comp.id();
        switch (comp.type()) {
            case "display" -> {
                assertValidBinding(comp.binding(), dataSources, "component '" + id + "'.binding");
                if (!isBlank(comp.fallbackBinding())) {
                    assertValidBinding(comp.fallbackBinding(), dataSources, "component '" + id + "'.fallback_binding");
                }
            }
            case "switch" -> {
                assertValidBinding(comp.binding(), dataSources, "component '" + id + "'.binding");
                RpcMethodSpec rpc = assertPublicRpc(comp.rpcMethod(), methodsByName, id);
                ParamPropertySpec prop = assertParamExists(rpc, comp.paramKey(), id);
                if (!"boolean".equals(prop.type())) {
                    throw fail("switch component '" + id + "' param '" + comp.paramKey() + "' must be boolean");
                }
            }
            case "select" -> {
                assertValidBinding(comp.binding(), dataSources, "component '" + id + "'.binding");
                RpcMethodSpec rpc = assertPublicRpc(comp.rpcMethod(), methodsByName, id);
                assertParamExists(rpc, comp.paramKey(), id);
                if (comp.options() == null || comp.options().isEmpty()) {
                    throw fail("select component '" + id + "' requires non-empty options");
                }
                for (SelectOptionSpec opt : comp.options()) {
                    if (opt == null || isBlank(opt.value()) || isBlank(opt.label())) {
                        throw fail("select component '" + id + "' has invalid option");
                    }
                }
            }
            case "slider" -> {
                assertValidBinding(comp.binding(), dataSources, "component '" + id + "'.binding");
                RpcMethodSpec rpc = assertPublicRpc(comp.rpcMethod(), methodsByName, id);
                ParamPropertySpec prop = assertParamExists(rpc, comp.paramKey(), id);
                if (!"integer".equals(prop.type()) && !"number".equals(prop.type())) {
                    throw fail("slider component '" + id + "' param '" + comp.paramKey() + "' must be integer or number");
                }
                if (comp.min() == null || comp.max() == null || comp.step() == null) {
                    throw fail("slider component '" + id + "' requires min, max, and step");
                }
                if (comp.min() >= comp.max()) {
                    throw fail("slider component '" + id + "' must have min < max");
                }
                if (comp.step() <= 0) {
                    throw fail("slider component '" + id + "' must have step > 0");
                }
                if (comp.presets() != null) {
                    for (Double preset : comp.presets()) {
                        if (preset == null || preset < comp.min() || preset > comp.max()) {
                            throw fail("slider component '" + id + "' preset " + preset + " is outside [min, max]");
                        }
                    }
                }
            }
            case "button" -> assertPublicRpc(comp.rpcMethod(), methodsByName, id);
            case "form" -> {
                RpcMethodSpec rpc = assertPublicRpc(comp.rpcMethod(), methodsByName, id);
                if (comp.fields() == null || comp.fields().isEmpty()) {
                    throw fail("form component '" + id + "' requires non-empty fields");
                }
                for (FormFieldSpec field : comp.fields()) {
                    if (field == null || isBlank(field.paramKey()) || isBlank(field.label())) {
                        throw fail("form component '" + id + "' has incomplete field");
                    }
                    if (isBlank(field.inputType()) || !VALID_INPUT_TYPES.contains(field.inputType())) {
                        throw fail("form component '" + id + "' field '" + field.paramKey() + "' has invalid input_type");
                    }
                    assertParamExists(rpc, field.paramKey(), id);
                    if (!isBlank(field.binding())) {
                        assertValidBinding(field.binding(), dataSources, "form '" + id + "' field '" + field.paramKey() + "'.binding");
                    }
                    if (field.min() != null && field.max() != null && field.min() > field.max()) {
                        throw fail("form component '" + id + "' field '" + field.paramKey() + "' has min > max");
                    }
                }
            }
            default -> throw fail("unsupported sdui component type: " + comp.type());
        }
    }

    private void assertValidBinding(String binding, DataSourcesSpec dataSources, String context) {
        if (isBlank(binding)) {
            throw fail(context + " is required");
        }
        var matcher = BINDING_PATTERN.matcher(binding);
        if (!matcher.matches()) {
            throw fail(context + " '" + binding + "' must match telemetry.<key>, attributes.client.<key>, or attributes.shared.<key>");
        }
        String scope = matcher.group(1);
        String key = matcher.group(2);
        boolean exists = switch (scope) {
            case "telemetry" -> dataSources.telemetry() != null && dataSources.telemetry().containsKey(key);
            case "attributes.client" -> dataSources.attributes() != null
                    && dataSources.attributes().client() != null
                    && dataSources.attributes().client().containsKey(key);
            case "attributes.shared" -> dataSources.attributes() != null
                    && dataSources.attributes().shared() != null
                    && dataSources.attributes().shared().containsKey(key);
            default -> false;
        };
        if (!exists) {
            throw fail(context + " '" + binding + "' does not exist in data_sources");
        }
    }

    private RpcMethodSpec assertPublicRpc(String rpcMethod, Map<String, RpcMethodSpec> methodsByName, String componentId) {
        if (isBlank(rpcMethod)) {
            throw fail("sdui component '" + componentId + "' requires rpc_method");
        }
        RpcMethodSpec spec = methodsByName.get(rpcMethod);
        if (spec == null) {
            throw fail("sdui component '" + componentId + "' references unknown rpc_method '" + rpcMethod + "'");
        }
        if (!"public".equals(spec.visibility())) {
            throw fail("sdui component '" + componentId + "' cannot reference internal rpc_method '" + rpcMethod + "'");
        }
        return spec;
    }

    private ParamPropertySpec assertParamExists(RpcMethodSpec rpc, String paramKey, String componentId) {
        if (isBlank(paramKey)) {
            throw fail("sdui component '" + componentId + "' requires param_key");
        }
        Map<String, ParamPropertySpec> props = rpc.paramsSchema() != null && rpc.paramsSchema().properties() != null
                ? rpc.paramsSchema().properties()
                : Map.of();
        ParamPropertySpec prop = props.get(paramKey);
        if (prop == null) {
            throw fail("sdui component '" + componentId + "' references unknown param_key '" + paramKey + "' in rpc_method '" + rpc.method() + "'");
        }
        return prop;
    }

    private Object canonicalizeNode(JsonNode node, boolean isRoot) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                if (isRoot && "$schema".equals(entry.getKey())) {
                    continue;
                }
                sorted.put(entry.getKey(), canonicalizeNode(entry.getValue(), false));
            }
            return new LinkedHashMap<>(sorted);
        }
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode child : node) {
                list.add(canonicalizeNode(child, false));
            }
            return list;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isIntegralNumber()) {
            return node.bigIntegerValue();
        }
        if (node.isNumber()) {
            return node.decimalValue().stripTrailingZeros();
        }
        return node.asString();
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static BadRequestException fail(String detail) {
        return new BadRequestException("ota.error.manifest_validation_failed", detail);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
