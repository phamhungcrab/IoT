package vn.edu.hust.smarthome.dto.rpc;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record RpcCommandRequest(
        @NotBlank(message = "{validation.required}")
        String deviceId,
        @NotBlank(message = "{validation.required}")
        String method,
        Map<String, Object> params
) {
}
