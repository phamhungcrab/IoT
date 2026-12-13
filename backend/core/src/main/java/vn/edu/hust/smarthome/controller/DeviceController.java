package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import vn.edu.hust.smarthome.dto.device.CreateDeviceRequest;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.PatchDeviceRequest;
import vn.edu.hust.smarthome.dto.device.UpdateDeviceRequest;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceService;

@RestController
@RequestMapping("/smarthome/api/v1/devices")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Devices", description = "API CRUD và truy vấn thiết bị IoT (Node A, Node B) kèm trạng thái telemetry mới nhất")
public class DeviceController {

    private final DeviceService deviceService;

    @GetMapping
    @Operation(summary = "Danh sách thiết bị có phân trang và lọc theo nhà, phòng, loại, trạng thái")
    public ResponseEntity<ApiResponse<PageResponse<DeviceResponse>>> listDevices(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(required = false) Long homeId,
            @RequestParam(required = false) Long roomId,
            @RequestParam(required = false) DeviceType deviceType,
            @RequestParam(required = false) ConnectionStatus connectionStatus,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PageResponse<DeviceResponse> page = deviceService.listDevices(
                currentUser, homeId, roomId, deviceType, connectionStatus, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @GetMapping("/{deviceId}")
    @Operation(summary = "Lấy chi tiết thiết bị theo ID")
    public ResponseEntity<ApiResponse<DeviceResponse>> getDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId
    ) {
        DeviceResponse response = deviceService.getDevice(currentUser, deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @PostMapping
    @Operation(summary = "Đăng ký thiết bị mới (ROLE_ADMIN / OWNER / ADMIN)")
    public ResponseEntity<ApiResponse<DeviceResponse>> createDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody CreateDeviceRequest request
    ) {
        DeviceResponse response = deviceService.createDevice(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("device.create.success"), response, HttpStatus.CREATED));
    }

    @PutMapping("/{deviceId}")
    @Operation(summary = "Cập nhật toàn phần thông tin thiết bị (ROLE_ADMIN / OWNER / ADMIN)")
    public ResponseEntity<ApiResponse<DeviceResponse>> updateDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId,
            @Valid @RequestBody UpdateDeviceRequest request
    ) {
        DeviceResponse response = deviceService.updateDevice(currentUser, deviceId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.update.success"), response));
    }

    @PatchMapping("/{deviceId}")
    @Operation(summary = "Cập nhật từng phần thông tin thiết bị (ROLE_ADMIN / OWNER / ADMIN)")
    public ResponseEntity<ApiResponse<DeviceResponse>> patchDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId,
            @Valid @RequestBody PatchDeviceRequest request
    ) {
        DeviceResponse response = deviceService.patchDevice(currentUser, deviceId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.update.success"), response));
    }

    @DeleteMapping("/{deviceId}")
    @Operation(summary = "Xóa thiết bị (chỉ ROLE_ADMIN / OWNER)")
    public ResponseEntity<ApiResponse<Void>> deleteDevice(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable String deviceId
    ) {
        deviceService.deleteDevice(currentUser, deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("device.delete.success"), null));
    }
}
