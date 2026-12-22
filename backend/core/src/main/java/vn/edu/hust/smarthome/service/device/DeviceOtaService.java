package vn.edu.hust.smarthome.service.device;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.IdentitySpec;
import vn.edu.hust.smarthome.dto.ota.OtaPackageUploadResponse;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway;
import vn.edu.hust.smarthome.utils.RpcManifestValidator;

import java.io.IOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class DeviceOtaService {

    private final RpcManifestValidator rpcManifestValidator;
    private final ThingsboardGateway thingsboardGateway;
    private final SmarthomeProperties properties;

    public OtaPackageUploadResponse uploadOtaPackage(
            MultipartFile firmwareFile,
            MultipartFile rpcManifestFile,
            String tag,
            String releaseNotes
    ) {
        if (firmwareFile == null || firmwareFile.isEmpty()) {
            throw new BadRequestException("ota.error.firmware_file_required");
        }
        long maxFirmwareBytes = properties.getOta().getMaxFirmwareSizeBytes();
        if (firmwareFile.getSize() > maxFirmwareBytes) {
            throw new BadRequestException("ota.error.firmware_file_too_large", maxFirmwareBytes);
        }

        if (rpcManifestFile == null || rpcManifestFile.isEmpty()) {
            throw new BadRequestException("ota.error.manifest_file_required");
        }
        long maxManifestBytes = properties.getOta().getMaxManifestSizeBytes();
        if (rpcManifestFile.getSize() > maxManifestBytes) {
            throw new BadRequestException("ota.error.manifest_file_too_large", maxManifestBytes);
        }

        // Đọc file gửi lên
        byte[] firmwareBytes = readBytes(firmwareFile, "ota.error.firmware_file_required");
        byte[] manifestBytes = readBytes(rpcManifestFile, "ota.error.manifest_file_required");

        // Validate file manifest
        RpcManifestValidator.ValidatedManifest validated = rpcManifestValidator.validateAndHash(manifestBytes);
        IdentitySpec identity = validated.manifest().identity();
        SmarthomeProperties.Pki.ModelSpec modelSpec =
                properties.getPki().getAllowedModels().get(identity.modelCode());

        String checksumSha256 = sha256Hex(firmwareBytes);
        String safeFileName = sanitizeFileName(firmwareFile.getOriginalFilename(), identity.firmwareTitle(), identity.firmwareVersion());
        String cleanTag = normalizeOptional(tag);
        String cleanReleaseNotes = normalizeOptional(releaseNotes);

        // Upload file firmware lên thingsboard + đính kèm manifest vào server attr
        ThingsboardGateway.TbOtaUploadResult result = thingsboardGateway.uploadOtaPackage(
                new ThingsboardGateway.TbOtaUploadCommand(
                        modelSpec.getTbProfileType(),
                        identity.modelCode(),
                        identity.firmwareTitle().trim(),
                        identity.firmwareVersion().trim(),
                        cleanTag,
                        cleanReleaseNotes,
                        safeFileName,
                        firmwareBytes,
                        checksumSha256,
                        validated.canonicalMap(),
                        validated.manifestHash()
                )
        );

        return OtaPackageUploadResponse.builder()
                .otaPackageId(result.otaPackageId())
                .deviceProfileId(result.deviceProfileId())
                .modelCode(identity.modelCode())
                .deviceType(modelSpec.getDeviceType())
                .title(result.title())
                .version(result.version())
                .tag(result.tag() != null ? result.tag() : cleanTag)
                .fileName(result.fileName() != null ? result.fileName() : safeFileName)
                .dataSize(result.dataSize())
                .checksumAlgorithm(result.checksumAlgorithm())
                .checksumSha256(result.checksumSha256())
                .manifestHash(validated.manifestHash())
                .releaseNotes(cleanReleaseNotes)
                .createdAt(result.createdAt())
                .build();
    }

    private byte[] readBytes(MultipartFile file, String errorKey) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException(errorKey);
        }
    }

    private static String sanitizeFileName(String originalName, String title, String version) {
        if (originalName != null && !originalName.isBlank()) {
            String base = Path.of(originalName).getFileName().toString().trim();
            String cleaned = base.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!cleaned.isBlank() && !cleaned.equals(".") && !cleaned.equals("..")) {
                return cleaned;
            }
        }
        String safeTitle = title.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        return safeTitle + "-" + version.trim() + ".bin";
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
