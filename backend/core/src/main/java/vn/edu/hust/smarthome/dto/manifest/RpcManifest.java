package vn.edu.hust.smarthome.dto.manifest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = false)
public record RpcManifest(
        @JsonProperty("$schema") String jsonSchema,
        @JsonProperty("schema_version") String schemaVersion,
        @JsonProperty("identity") IdentitySpec identity,
        @JsonProperty("ota_policy") OtaPolicySpec otaPolicy,
        @JsonProperty("data_sources") DataSourcesSpec dataSources,
        @JsonProperty("rpc_methods") List<RpcMethodSpec> rpcMethods,
        @JsonProperty("sdui") SduiSpec sdui
) {

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record IdentitySpec(
            @JsonProperty("model_code") String modelCode,
            @JsonProperty("device_type") String deviceType,
            @JsonProperty("firmware_title") String firmwareTitle,
            @JsonProperty("firmware_version") String firmwareVersion,
            @JsonProperty("hardware_constraints") HardwareConstraintsSpec hardwareConstraints
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record HardwareConstraintsSpec(
            @JsonProperty("chip") String chip,
            @JsonProperty("max_mqtt_packet_bytes") Integer maxMqttPacketBytes,
            @JsonProperty("supports_tls") Boolean supportsTls
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record OtaPolicySpec(
            @JsonProperty("mode") String mode,
            @JsonProperty("checksum_algorithm") String checksumAlgorithm,
            @JsonProperty("reported_title_attr") String reportedTitleAttr,
            @JsonProperty("reported_version_attr") String reportedVersionAttr,
            @JsonProperty("state_key") String stateKey,
            @JsonProperty("error_key") String errorKey
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record DataSourcesSpec(
            @JsonProperty("telemetry") Map<String, FieldSpec> telemetry,
            @JsonProperty("attributes") AttributesSourceSpec attributes
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record AttributesSourceSpec(
            @JsonProperty("client") Map<String, FieldSpec> client,
            @JsonProperty("shared") Map<String, FieldSpec> shared
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record FieldSpec(
            @JsonProperty("type") String type,
            @JsonProperty("unit") String unit,
            @JsonProperty("precision") Integer precision,
            @JsonProperty("nullable") Boolean nullable,
            @JsonProperty("min") Double min,
            @JsonProperty("max") Double max,
            @JsonProperty("enum_values") List<String> enumValues,
            @JsonProperty("fallback_key") String fallbackKey,
            @JsonProperty("description") String description
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record RpcMethodSpec(
            @JsonProperty("method") String method,
            @JsonProperty("aliases") List<String> aliases,
            @JsonProperty("visibility") String visibility,
            @JsonProperty("direction") String direction,
            @JsonProperty("min_role") String minRole,
            @JsonProperty("timeout_ms") Integer timeoutMs,
            @JsonProperty("description") String description,
            @JsonProperty("params_schema") ParamsSchemaSpec paramsSchema,
            @JsonProperty("cross_field_rules") List<CrossFieldRuleSpec> crossFieldRules,
            @JsonProperty("response_schema") ResponseSchemaSpec responseSchema,
            @JsonProperty("side_effects") SideEffectsSpec sideEffects
    ) {
        public boolean isMethodTwoway(){ return "two_way".equals(direction); }
        public boolean isInternal(){ return "internal".equals(visibility); }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ParamsSchemaSpec(
            @JsonProperty("type") String type,
            @JsonProperty("required") List<String> required,
            @JsonProperty("additionalProperties") Boolean additionalProperties,
            @JsonProperty("minProperties") Integer minProperties,
            @JsonProperty("properties") Map<String, ParamPropertySpec> properties
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ParamPropertySpec(
            @JsonProperty("type") String type,
            @JsonProperty("minimum") Double minimum,
            @JsonProperty("maximum") Double maximum,
            @JsonProperty("enum") List<String> enumValues,
            @JsonProperty("description") String description
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record CrossFieldRuleSpec(
            @JsonProperty("rule_id") String ruleId,
            @JsonProperty("left_field") String leftField,
            @JsonProperty("op") String op,
            @JsonProperty("right_field") String rightField,
            @JsonProperty("message") String message
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ResponseSchemaSpec(
            @JsonProperty("success_field") String successField,
            @JsonProperty("reason_field") String reasonField,
            @JsonProperty("reported_fields") List<String> reportedFields
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SideEffectsSpec(
            @JsonProperty("implies_telemetry") Map<String, Object> impliesTelemetry,
            @JsonProperty("persists_nvs") Boolean persistsNvs,
            @JsonProperty("updates_telemetry") List<String> updatesTelemetry,
            @JsonProperty("updates_client_attributes") List<String> updatesClientAttributes
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SduiSpec(
            @JsonProperty("version") Integer version,
            @JsonProperty("sections") List<SduiSectionSpec> sections
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SduiSectionSpec(
            @JsonProperty("id") String id,
            @JsonProperty("title") String title,
            @JsonProperty("min_role") String minRole,
            @JsonProperty("components") List<SduiComponentSpec> components
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SduiComponentSpec(
            @JsonProperty("id") String id,
            @JsonProperty("type") String type,
            @JsonProperty("label") String label,
            @JsonProperty("description") String description,
            @JsonProperty("icon") String icon,
            @JsonProperty("unit") String unit,
            @JsonProperty("null_text") String nullText,
            @JsonProperty("binding") String binding,
            @JsonProperty("fallback_binding") String fallbackBinding,
            @JsonProperty("rpc_method") String rpcMethod,
            @JsonProperty("param_key") String paramKey,
            @JsonProperty("options") List<SelectOptionSpec> options,
            @JsonProperty("min") Double min,
            @JsonProperty("max") Double max,
            @JsonProperty("step") Double step,
            @JsonProperty("presets") List<Double> presets,
            @JsonProperty("static_params") Map<String, Object> staticParams,
            @JsonProperty("confirm_message") String confirmMessage,
            @JsonProperty("submit_label") String submitLabel,
            @JsonProperty("fields") List<FormFieldSpec> fields
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SelectOptionSpec(
            @JsonProperty("value") String value,
            @JsonProperty("label") String label
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record FormFieldSpec(
            @JsonProperty("param_key") String paramKey,
            @JsonProperty("input_type") String inputType,
            @JsonProperty("label") String label,
            @JsonProperty("binding") String binding,
            @JsonProperty("min") Double min,
            @JsonProperty("max") Double max,
            @JsonProperty("step") Double step,
            @JsonProperty("unit") String unit
    ) {
    }
}
