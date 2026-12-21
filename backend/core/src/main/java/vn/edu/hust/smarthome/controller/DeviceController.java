package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.PatchDeviceRequest;
import vn.edu.hust.smarthome.dto.device.RotateDeviceTokenResponse;
import vn.edu.hust.smarthome.dto.device.UpdateDeviceRequest;
import vn.edu.hust.smarthome.dto.telemetry.DeviceAttributesResponse;
import vn.edu.hust.smarthome.dto.telemetry.DeviceLatestTelemetryResponse;
import vn.edu.hust.smarthome.dto.telemetry.TelemetryHistoryResponse;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceProvisioningService;
import vn.edu.hust.smarthome.service.DeviceService;
import vn.edu.hust.smarthome.service.TelemetryQueryService;

import java.time.Instant;
import java.time.OffsetDateTime;

@RestController
@RequestMapping("/smarthome/api/v1/devices")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Devices", description = "API truy vấn, cập nhật, xoay vòng token và unbind thiết bị IoT đã xác thực X.509")
public class DeviceController {

    private final DeviceService deviceService;
    private final DeviceProvisioningService deviceProvisioningService;
    private final TelemetryQueryService telemetryQueryService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (#homeId == null ? hasRole('USER') : @homePerm.canAccessHome(principal, #homeId))")
    @Operation(summary = "Danh sách thiết bị có phân trang và lọc theo nhà, phòng, loại, trạng thái")
    public ResponseEntity<ApiResponse<PageResponse<DeviceResponse>>> listDevices(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(value = "home_id", required = false) Long homeId,
            @RequestParam(value = "room_id", required = false) Long roomId,
            @RequestParam(value = "device_type", required = false) DeviceType deviceType,
            @RequestParam(value = "connection_status", required = false) ConnectionStatus connectionStatus,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PageResponse<DeviceResponse> page = deviceService.listDevices(
                currentUser, homeId, roomId, deviceType, connectionStatus, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @GetMapping("/{deviceId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #deviceId)")
    @Operation(summary = "Lấy chi tiết thiết bị theo ID")
    public ResponseEntity<ApiResponse<DeviceResponse>> getDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId
    ) {
        DeviceResponse response = deviceService.getDevice(currentUser, deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @PutMapping("/{deviceId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageDevice(principal, #deviceId)")
    @Operation(summary = "Cập nhật tên và phòng đặt thiết bị (ROLE_ADMIN / Home ADMIN)")
    public ResponseEntity<ApiResponse<DeviceResponse>> updateDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId,
            @Valid @RequestBody UpdateDeviceRequest request
    ) {
        DeviceResponse response = deviceService.updateDevice(currentUser, deviceId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.update.success"), response));
    }

    @PatchMapping("/{deviceId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageDevice(principal, #deviceId)")
    @Operation(summary = "Cập nhật từng phần tên hoặc phòng đặt thiết bị (ROLE_ADMIN / Home ADMIN)")
    public ResponseEntity<ApiResponse<DeviceResponse>> patchDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId,
            @Valid @RequestBody PatchDeviceRequest request
    ) {
        DeviceResponse response = deviceService.patchDevice(currentUser, deviceId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.update.success"), response));
    }

    @PostMapping("/{deviceId}/rotate-token")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageDevice(principal, #deviceId)")
    @Operation(summary = "Xoay vòng ThingsBoard ACCESS_TOKEN cho thiết bị (ROLE_ADMIN / Home ADMIN)")
    public ResponseEntity<ApiResponse<RotateDeviceTokenResponse>> rotateDeviceToken(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId
    ) {
        RotateDeviceTokenResponse response = deviceProvisioningService.rotateDeviceToken(currentUser, deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.token.rotate_success"), response));
    }

    @GetMapping("/{deviceId}/telemetry/history")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #deviceId)")
    @Operation(summary = "Lấy lịch sử telemetry của thiết bị từ ThingsBoard REST API")
    public ResponseEntity<ApiResponse<TelemetryHistoryResponse>> getTelemetryHistory(
            @PathVariable String deviceId,
            @RequestParam(required = false) String keys,
            @RequestParam("start_ts") OffsetDateTime startTs,
            @RequestParam("end_ts") OffsetDateTime endTs,
            @RequestParam(value = "interval_ms", required = false) Long intervalMs,
            @RequestParam(required = false, defaultValue = "NONE") String agg,
            @RequestParam(required = false) Integer limit
    ) {
        TelemetryHistoryResponse response = telemetryQueryService.getTelemetryHistory(
                deviceId, keys, startTs.toInstant(), endTs.toInstant(), intervalMs, agg, limit
        );
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @GetMapping("/{deviceId}/telemetry/latest")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #deviceId)")
    @Operation(summary = "Lấy telemetry mới nhất")
    public ResponseEntity<ApiResponse<DeviceLatestTelemetryResponse>> getLatestTelemetry(
            @PathVariable String deviceId,
            @RequestParam(required = false) String keys,
            @RequestParam(required = false, defaultValue = "false") boolean refresh
    ) {
        DeviceLatestTelemetryResponse response = telemetryQueryService.getLatestTelemetry(deviceId, keys, refresh);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @GetMapping("/{deviceId}/attributes")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #deviceId)")
    @Operation(summary = "Lấy attributes thiết bị từ ThingsBoard REST API")
    public ResponseEntity<ApiResponse<DeviceAttributesResponse>> getDeviceAttributes(
            @PathVariable String deviceId,
            @RequestParam(required = false, defaultValue = "CLIENT_SCOPE") String scope,
            @RequestParam(required = false) String keys
    ) {
        DeviceAttributesResponse response = telemetryQueryService.getDeviceAttributes(deviceId, scope, keys);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @DeleteMapping("/{deviceId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageDevice(principal, #deviceId)")
    @Operation(summary = "Unbind thiết bị khỏi nhà và thu hồi ACCESS_TOKEN trên ThingsBoard")
    public ResponseEntity<ApiResponse<Void>> deleteDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId
    ) {
        deviceService.deleteDevice(currentUser, deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.delete.success"), null));
    }
}
