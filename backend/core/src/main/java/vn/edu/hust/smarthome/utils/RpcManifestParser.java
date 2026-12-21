package vn.edu.hust.smarthome.utils;

import com.google.gson.JsonElement;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;

import java.util.Map;

public final class RpcManifestParser {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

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
}
