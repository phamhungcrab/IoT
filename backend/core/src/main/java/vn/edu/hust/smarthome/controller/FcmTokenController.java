package vn.edu.hust.smarthome.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
import vn.edu.hust.smarthome.dto.fcm.FcmTokenResponse;
import vn.edu.hust.smarthome.dto.fcm.RegisterFcmTokenRequest;
import vn.edu.hust.smarthome.dto.fcm.UnregisterFcmTokenRequest;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.fcm.FcmTokenService;

import java.util.List;

@RestController
@RequestMapping("/smarthome/api/v1/users/me/fcm-tokens")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "FCM Notifications", description = "Đăng ký và quản lý thiết bị nhận thông báo đẩy (Firebase Cloud Messaging)")
public class FcmTokenController {

    private final FcmTokenService fcmTokenService;

    @PostMapping
    @Operation(summary = "Đăng ký hoặc cập nhật FCM token của thiết bị hiện tại")
    public ResponseEntity<ApiResponse<FcmTokenResponse>> registerToken(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody RegisterFcmTokenRequest request
    ) {
        FcmTokenResponse response = fcmTokenService.registerOrUpdateToken(currentUser, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("fcm.token.register.success"), response));
    }

    @GetMapping
    @Operation(summary = "Lấy danh sách thiết bị đang nhận thông báo FCM của tài khoản hiện tại")
    public ResponseEntity<ApiResponse<List<FcmTokenResponse>>> listMyTokens(
            @AuthenticationPrincipal UserPrincipal currentUser
    ) {
        List<FcmTokenResponse> tokens = fcmTokenService.listMyActiveTokens(currentUser);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), tokens));
    }

    @PostMapping("/unregister")
    @Operation(summary = "Hủy đăng ký FCM token theo giá trị token")
    public ResponseEntity<ApiResponse<Void>> unregisterToken(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody UnregisterFcmTokenRequest request
    ) {
        fcmTokenService.unregisterToken(currentUser, request.getToken());
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("fcm.token.unregister.success"), null));
    }

    @DeleteMapping("/{tokenId}")
    @Operation(summary = "Hủy đăng ký thiết bị nhận thông báo theo ID")
    public ResponseEntity<ApiResponse<Void>> unregisterTokenById(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long tokenId
    ) {
        fcmTokenService.unregisterTokenById(currentUser, tokenId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("fcm.token.unregister.success"), null));
    }
}
