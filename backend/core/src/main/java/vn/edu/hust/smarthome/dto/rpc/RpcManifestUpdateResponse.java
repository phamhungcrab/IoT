package vn.edu.hust.smarthome.dto.rpc;

import lombok.Builder;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.time.Instant;

@Builder
public record RpcManifestUpdateResponse(
        String otaPackageId,
        String deviceProfileId,
        String modelCode,
        DeviceType deviceType,
        String firmwareTitle,
        String firmwareVersion,
        String manifestHash,
        String tag,
        String releaseNotes,
        Instant updatedAt
) {
}
