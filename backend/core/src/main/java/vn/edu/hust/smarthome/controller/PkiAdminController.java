package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.pki.RevokeCertificateRequest;
import vn.edu.hust.smarthome.dto.pki.RevokedCertificateResponse;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.device.DeviceProvisioningService;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardService;

@RestController
@RequestMapping("/smarthome/api/v1/pki/revocations")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "PKI Admin (CRL)", description = "Quản trị danh sách thu hồi chứng chỉ X.509 mức Thiết bị & Intermediate CA (chỉ ROLE_ADMIN)")
public class PkiAdminController {

    private final DeviceProvisioningService deviceProvisioningService;
    private final ThingsboardService thingsboardService;

    @GetMapping
    @Operation(summary = "Danh sách chứng chỉ đang bị thu hồi")
    public ResponseEntity<ApiResponse<PageResponse<RevokedCertificateResponse>>> listRevocations(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        PageResponse<RevokedCertificateResponse> page = deviceProvisioningService.listRevocations(pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Thu hồi chứng chỉ thiết bị hoặc nhánh Intermediate CA, đồng thời thu hồi toàn bộ access_token")
    public ResponseEntity<ApiResponse<RevokedCertificateResponse>> revokeCertificate(
            @AuthenticationPrincipal UserPrincipal admin,
            @Valid @RequestBody RevokeCertificateRequest request
    ) {
        RevokedCertificateResponse response = deviceProvisioningService.revokeCertificate(admin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("pki.revocation.create_success"), response, HttpStatus.CREATED));
    }

    @DeleteMapping("/{certSerialNumber}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Gỡ bỏ bản ghi thu hồi chứng chỉ khỏi CRL")
    public ResponseEntity<ApiResponse<Void>> unrevokeCertificate(@PathVariable String certSerialNumber) {
        deviceProvisioningService.unrevokeCertificate(certSerialNumber);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("pki.revocation.delete_success"), null));
    }
}
