package vn.edu.hust.smarthome.utils;

import com.google.gson.JsonElement;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;

import java.util.Map;

public final class RpcManifestParser {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> MAP_TYPE_REF = new TypeReference<>() {
    };

    private RpcManifestParser() {
    }

    public static RpcManifest parse(Object rawSchema) {
        if (rawSchema == null) {
            return null;
        }

        try {
            return switch (rawSchema) {
                case RpcManifest manifest -> manifest;
                case JsonElement element -> element.isJsonObject()
                        ? JSON_MAPPER.readValue(element.toString(), RpcManifest.class)
                        : null;
                case Map<?, ?> map -> map.isEmpty()
                        ? null
                        : JSON_MAPPER.convertValue(map, RpcManifest.class);
                case String str when !str.isBlank() -> JSON_MAPPER.readValue(str, RpcManifest.class);
                default -> null;
            };
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "Failed to deserialize OTA_PACKAGE rpc_schema into RpcManifest: " + ex.getMessage(), ex
            );
        }
    }

    public static Map<String, Object> parseToMap(Object rawSchema) {
        if (rawSchema == null) {
            return null;
        }

        try {
            Map<String, Object> result = switch (rawSchema) {
                case Map<?, ?> map -> map.isEmpty()
                        ? null
                        : JSON_MAPPER.convertValue(map, MAP_TYPE_REF);
                case JsonElement element -> element.isJsonObject()
                        ? JSON_MAPPER.readValue(element.toString(), MAP_TYPE_REF)
                        : null;
                case String str when !str.isBlank() -> JSON_MAPPER.readValue(str, MAP_TYPE_REF);
                case RpcManifest manifest -> JSON_MAPPER.convertValue(manifest, MAP_TYPE_REF);
                default -> null;
            };
            return (result == null || result.isEmpty()) ? null : result;
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "Failed to deserialize OTA_PACKAGE rpc_schema into Map: " + ex.getMessage(), ex
            );
        }
    }
}
