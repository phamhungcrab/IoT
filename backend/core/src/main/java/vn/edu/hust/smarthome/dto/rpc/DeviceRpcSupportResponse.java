package vn.edu.hust.smarthome.dto.rpc;

import lombok.Builder;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;

@Builder
public record DeviceRpcSupportResponse(
        String deviceId,
        String modelCode,
        String otaPackageId,
        String firmwareTitle,
        String firmwareVersion,
        String manifestHash,
        RpcManifest rpcSchema
) {
}
