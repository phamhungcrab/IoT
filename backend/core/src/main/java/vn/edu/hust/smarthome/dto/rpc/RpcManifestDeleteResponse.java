package vn.edu.hust.smarthome.dto.rpc;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record RpcManifestDeleteResponse(
        String otaPackageId,
        String deviceProfileId,
        String modelCode,
        String firmwareTitle,
        String firmwareVersion,
        List<String> deletedKeys,
        Instant deletedAt
) {
}
