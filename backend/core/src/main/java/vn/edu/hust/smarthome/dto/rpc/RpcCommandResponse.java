package vn.edu.hust.smarthome.dto.rpc;

import lombok.Builder;
import vn.edu.hust.smarthome.entity.enums.ControlStatus;

import java.time.Instant;
import java.util.Map;

@Builder
public record RpcCommandResponse(
        Long controlLogId,
        String deviceId,
        String method,
        ControlStatus status,
        Map<String, Object> requestParams,
        Map<String, Object> responsePayload,
        Integer latencyMs,
        Instant executedAt
) {
}
