package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.ota.OtaPackageUploadResponse;
import vn.edu.hust.smarthome.service.device.DeviceOtaService;

@RestController
@RequestMapping("/smarthome/api/v1/devices")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Device OTA", description = "API phát hành gói firmware OTA lên ThingsBoard CE kèm rpc-manifest.json trong SERVER_SCOPE")
public class DeviceOtaController {

    private final DeviceOtaService deviceOtaService;

    @PostMapping(value = "/ota", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Upload firmware lên ThingsBoard CE, hỗ trợ ota và đính kèm rpc-manifest.json vào SERVER_SCOPE của OTA_PACKAGE")
    public ResponseEntity<ApiResponse<OtaPackageUploadResponse>> uploadOtaPackage(
            @RequestPart("firmware_file") MultipartFile firmwareFile,
            @RequestPart("rpc_manifest") MultipartFile rpcManifestFile,
            @RequestParam(value = "tag", required = false) String tag,
            @RequestParam(value = "release_notes", required = false) String releaseNotes
    ) {
        OtaPackageUploadResponse response = deviceOtaService.uploadOtaPackage(
                firmwareFile,
                rpcManifestFile,
                tag,
                releaseNotes
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("ota.upload.success"), response, HttpStatus.CREATED));
    }
}
