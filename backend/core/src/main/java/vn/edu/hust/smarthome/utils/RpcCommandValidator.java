package vn.edu.hust.smarthome.utils;

import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.CrossFieldRuleSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.ParamPropertySpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.ParamsSchemaSpec;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.RpcMethodSpec;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class RpcCommandValidator {

    public void validateParams(RpcMethodSpec spec, Map<String, Object> rawParams) {
        Map<String, Object> params = rawParams != null ? rawParams : Map.of();
        ParamsSchemaSpec schema = spec.paramsSchema();

        if (schema != null) {
            validateRequired(schema.required(), params);
            validateMinProperties(schema.minProperties(), params);
            validateAdditionalProperties(schema, params);
            validatePropertySpecs(schema.properties(), params);
        }

        validateCrossFieldRules(spec.crossFieldRules(), params);
    }

    private void validateRequired(List<String> required, Map<String, Object> params) {
        if (required == null || required.isEmpty()) {
            return;
        }
        for (String key : required) {
            if (!params.containsKey(key) || params.get(key) == null) {
                throw new BadRequestException("rpc.error.invalid_params", "missing required field '" + key + "'");
            }
        }
    }

    private void validateMinProperties(Integer minProperties, Map<String, Object> params) {
        if (minProperties != null && params.size() < minProperties) {
            throw new BadRequestException(
                    "rpc.error.invalid_params",
                    "at least " + minProperties + " property(ies) required"
            );
        }
    }

    private void validateAdditionalProperties(ParamsSchemaSpec schema, Map<String, Object> params) {
        if (!Boolean.FALSE.equals(schema.additionalProperties())) {
            return;
        }
        Map<String, ParamPropertySpec> defined = schema.properties() != null ? schema.properties() : Map.of();
        for (String key : params.keySet()) {
            if (!defined.containsKey(key)) {
                throw new BadRequestException("rpc.error.invalid_params", "unknown property '" + key + "'");
            }
        }
    }

    private void validatePropertySpecs(Map<String, ParamPropertySpec> propertySpecs, Map<String, Object> params) {
        if (propertySpecs == null || propertySpecs.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String key = entry.getKey();
            ParamPropertySpec propSpec = propertySpecs.get(key);
            if (propSpec == null) {
                continue;
            }
            Object value = entry.getValue();
            if (value == null) {
                throw new BadRequestException("rpc.error.invalid_params", "field '" + key + "' must not be null");
            }
            validatePropertyValue(key, propSpec, value);
        }
    }

    private void validatePropertyValue(String key, ParamPropertySpec propSpec, Object value) {
        String type = propSpec.type() != null ? propSpec.type().trim().toLowerCase(Locale.ROOT) : "";
        switch (type) {
            case "boolean" -> {
                if (!(value instanceof Boolean)) {
                    throw new BadRequestException("rpc.error.invalid_params", "field '" + key + "' must be boolean");
                }
            }
            case "integer" -> {
                if (!isIntegerValue(value)) {
                    throw new BadRequestException("rpc.error.invalid_params", "field '" + key + "' must be integer");
                }
                validateNumericBounds(key, propSpec, ((Number) value).doubleValue());
            }
            case "number" -> {
                if (!(value instanceof Number num) || !Double.isFinite(num.doubleValue())) {
                    throw new BadRequestException("rpc.error.invalid_params", "field '" + key + "' must be a finite number");
                }
                validateNumericBounds(key, propSpec, num.doubleValue());
            }
            case "string" -> {
                if (!(value instanceof String str)) {
                    throw new BadRequestException("rpc.error.invalid_params", "field '" + key + "' must be string");
                }
                validateEnum(key, propSpec.enumValues(), str);
            }
            default -> {
                // Unknown or unspecified schema type: still honor enum if present
                if (propSpec.enumValues() != null && !propSpec.enumValues().isEmpty()) {
                    validateEnum(key, propSpec.enumValues(), String.valueOf(value));
                }
            }
        }
        if (!"string".equals(type) && propSpec.enumValues() != null && !propSpec.enumValues().isEmpty()) {
            validateEnum(key, propSpec.enumValues(), String.valueOf(value));
        }
    }

    private boolean isIntegerValue(Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short
                || value instanceof Byte || value instanceof BigInteger) {
            return true;
        }
        if (value instanceof BigDecimal bd) {
            try {
                bd.toBigIntegerExact();
                return true;
            } catch (ArithmeticException ex) {
                return false;
            }
        }
        return false;
    }

    private void validateNumericBounds(String key, ParamPropertySpec propSpec, double val) {
        if (propSpec.minimum() != null && val < propSpec.minimum()) {
            throw new BadRequestException(
                    "rpc.error.invalid_params",
                    "field '" + key + "' must be >= " + propSpec.minimum()
            );
        }
        if (propSpec.maximum() != null && val > propSpec.maximum()) {
            throw new BadRequestException(
                    "rpc.error.invalid_params",
                    "field '" + key + "' must be <= " + propSpec.maximum()
            );
        }
    }

    private void validateEnum(String key, List<String> enumValues, String actual) {
        if (enumValues == null || enumValues.isEmpty()) {
            return;
        }
        if (!enumValues.contains(actual)) {
            throw new BadRequestException(
                    "rpc.error.invalid_params",
                    "field '" + key + "' must be one of " + enumValues
            );
        }
    }

    private void validateCrossFieldRules(List<CrossFieldRuleSpec> rules, Map<String, Object> params) {
        if (rules == null || rules.isEmpty()) {
            return;
        }
        for (CrossFieldRuleSpec rule : rules) {
            if (rule == null || rule.leftField() == null || rule.rightField() == null || rule.op() == null) {
                continue;
            }
            Object leftObj = params.get(rule.leftField());
            Object rightObj = params.get(rule.rightField());
            if (!(leftObj instanceof Number leftNum) || !(rightObj instanceof Number rightNum)) {
                continue;
            }
            double left = leftNum.doubleValue();
            double right = rightNum.doubleValue();
            if (!Double.isFinite(left) || !Double.isFinite(right)) {
                continue;
            }

            boolean satisfied = switch (rule.op().trim()) {
                case "<" -> left < right;
                case "<=" -> left <= right;
                case ">" -> left > right;
                case ">=" -> left >= right;
                case "==" -> Double.compare(left, right) == 0;
                case "!=" -> Double.compare(left, right) != 0;
                default -> true;
            };
            if (!satisfied) {
                String detail = (rule.message() != null && !rule.message().isBlank())
                        ? rule.message()
                        : rule.leftField() + " " + rule.op() + " " + rule.rightField()
                        + (rule.ruleId() != null ? " (" + rule.ruleId() + ")" : "");
                throw new BadRequestException("rpc.error.cross_field_violation", detail);
            }
        }
    }
}
