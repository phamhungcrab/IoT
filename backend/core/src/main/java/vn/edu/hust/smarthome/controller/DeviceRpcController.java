package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.rpc.DeviceRpcSupportResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandRequest;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandResponse;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceRpcService;

@RestController
@RequestMapping("/smarthome/api/v1/devices/rpc")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Device RPC", description = "API điều khiển thiết bị qua ThingsBoard RPC và khả năng hỗ trợ rpc functions")
public class DeviceRpcController {

    private final DeviceRpcService deviceRpcService;

    @GetMapping("/support")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #deviceId)")
    @Operation(summary = "Lấy danh sách RPC và cấu hình SDUI mà thiết bị hỗ trợ")
    public ResponseEntity<ApiResponse<DeviceRpcSupportResponse>> getSupportedRpc(
            @RequestParam String deviceId
    ) {
        DeviceRpcSupportResponse response = deviceRpcService.getSupportedRpc(deviceId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("rpc.support.success"), response));
    }

    @PostMapping("/command")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessDevice(principal, #request.deviceId())")
    @Operation(summary = "Gửi lệnh điều khiển RPC tới thiết bị")
    public ResponseEntity<ApiResponse<RpcCommandResponse>> sendRpcCommand(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody RpcCommandRequest request
    ) {
        RpcCommandResponse response = deviceRpcService.sendRpcCommand(currentUser, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("rpc.command.success"), response));
    }
}
