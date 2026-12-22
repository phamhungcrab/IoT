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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.home.HomeJoinRequestResponse;
import vn.edu.hust.smarthome.dto.user.AdminUpdateUserRequest;
import vn.edu.hust.smarthome.dto.user.CreateUserRequest;
import vn.edu.hust.smarthome.dto.user.UpdateMyProfileRequest;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.home.HomeService;
import vn.edu.hust.smarthome.service.user.UserService;

@RestController
@RequestMapping("/smarthome/api/v1/users")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Users", description = "API quản trị người dùng (ROLE_ADMIN), hồ sơ cá nhân, tra cứu và quản lý yêu cầu tham gia nhà")
public class UserController {

    private final UserService userService;
    private final HomeService homeService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Danh sách người dùng có phân trang và lọc (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<PageResponse<UserProfileResponse>>> listUsers(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(value = "system_role", required = false) SystemRole systemRole,
            @RequestParam(value = "is_active", required = false) Boolean isActive,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PageResponse<UserProfileResponse> page = userService.listUsers(currentUser, systemRole, isActive, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @GetMapping("/me")
    @Operation(summary = "Lấy hồ sơ tài khoản hiện tại")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getMyProfile(
            @AuthenticationPrincipal UserPrincipal currentUser
    ) {
        UserProfileResponse profile = userService.getMyProfile(currentUser);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), profile));
    }

    @PatchMapping("/me")
    @Operation(summary = "Cập nhật hồ sơ cá nhân (full_name, email)")
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateMyProfile(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody UpdateMyProfileRequest request
    ) {
        UserProfileResponse profile = userService.updateMyProfile(currentUser, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("user.update.success"), profile));
    }

    @GetMapping("/lookup")
    @Operation(summary = "Tra cứu nhanh người dùng ROLE_USER đang hoạt động theo username hoặc email")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> lookupUser(
            @RequestParam String identifier
    ) {
        UserSummaryResponse summary = userService.lookupActiveResident(identifier);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), summary));
    }

    @GetMapping("/me/join-requests")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Danh sách yêu cầu xin tham gia nhà của người dùng hiện tại")
    public ResponseEntity<ApiResponse<PageResponse<HomeJoinRequestResponse>>> listMyJoinRequests(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(required = false) JoinRequestStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PageResponse<HomeJoinRequestResponse> page = homeService.listMyJoinRequests(currentUser, status, pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @DeleteMapping("/me/join-requests/{requestId}")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Hủy yêu cầu xin tham gia nhà đang ở trạng thái PENDING")
    public ResponseEntity<ApiResponse<HomeJoinRequestResponse>> cancelMyJoinRequest(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long requestId
    ) {
        HomeJoinRequestResponse response = homeService.cancelMyJoinRequest(currentUser, requestId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.join_request.cancel.success"), response));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lấy chi tiết người dùng theo ID (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getUser(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long userId
    ) {
        UserProfileResponse profile = userService.getUser(currentUser, userId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), profile));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Tạo tài khoản người dùng mới (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<UserProfileResponse>> createUser(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody CreateUserRequest request
    ) {
        UserProfileResponse created = userService.createUser(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("user.create.success"), created, HttpStatus.CREATED));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cập nhật thông tin / quyền / trạng thái kích hoạt của người dùng (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateUser(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateUserRequest request
    ) {
        UserProfileResponse updated = userService.updateUser(currentUser, userId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("user.update.success"), updated));
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Xóa người dùng (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<Void>> deleteUser(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long userId
    ) {
        userService.deleteUser(currentUser, userId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("user.delete.success"), null));
    }
}
