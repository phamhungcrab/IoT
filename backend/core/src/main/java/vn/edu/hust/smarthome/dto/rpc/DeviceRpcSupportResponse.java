package vn.edu.hust.smarthome.dto.rpc;

import lombok.Builder;

import java.util.Map;

@Builder
public record DeviceRpcSupportResponse(
        String deviceId,
        String modelCode,
        String otaPackageId,
        String firmwareTitle,
        String firmwareVersion,
        String manifestHash,
        Map<String, Object> rpcSchema
) {
}
