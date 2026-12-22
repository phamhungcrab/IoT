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
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.home.AddHomeMemberRequest;
import vn.edu.hust.smarthome.dto.home.CreateHomeRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequestByCodeRequest;
import vn.edu.hust.smarthome.dto.home.HomeJoinRequestResponse;
import vn.edu.hust.smarthome.dto.home.HomeLookupResponse;
import vn.edu.hust.smarthome.dto.home.HomeMemberResponse;
import vn.edu.hust.smarthome.dto.home.HomeResponse;
import vn.edu.hust.smarthome.dto.home.ReviewJoinRequest;
import vn.edu.hust.smarthome.dto.home.UpdateHomeMemberRoleRequest;
import vn.edu.hust.smarthome.dto.home.UpdateHomeRequest;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.home.HomeService;

import java.util.List;

@RestController
@RequestMapping("/smarthome/api/v1/homes")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Homes", description = "API quản lý ngôi nhà, phân quyền thành viên (ADMIN / MEMBER) và yêu cầu xin tham gia nhà")
public class HomeController {

    private final HomeService homeService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Tạo ngôi nhà mới, chỉ định Home ADMIN và thêm thành viên ban đầu (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<HomeResponse>> createHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody CreateHomeRequest request
    ) {
        HomeResponse created = homeService.createHome(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("home.create.success"), created, HttpStatus.CREATED));
    }

    @GetMapping
    @Operation(summary = "Danh sách ngôi nhà (ROLE_ADMIN thấy toàn bộ; ROLE_USER thấy nhà đang tham gia)")
    public ResponseEntity<ApiResponse<PageResponse<HomeResponse>>> listHomes(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(required = false) String keyword,
            @RequestParam(value = "admin_user_id", required = false) Long adminUserId,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PageResponse<HomeResponse> page = homeService.listHomes(currentUser, keyword, adminUserId, pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @GetMapping("/lookup")
    @Operation(summary = "Tra cứu thông tin cơ bản ngôi nhà theo home_id hoặc invite_code trước khi gửi yêu cầu tham gia")
    public ResponseEntity<ApiResponse<HomeLookupResponse>> lookupHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @RequestParam(value = "home_id", required = false) Long homeId,
            @RequestParam(value = "invite_code", required = false) String inviteCode
    ) {
        HomeLookupResponse lookup = homeService.lookupHome(currentUser, homeId, inviteCode);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), lookup));
    }

    @PostMapping("/join-requests/by-code")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "User ngoài nhà gửi yêu cầu tham gia bằng invite_code")
    public ResponseEntity<ApiResponse<HomeJoinRequestResponse>> createJoinRequestByCode(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody CreateJoinRequestByCodeRequest request
    ) {
        HomeJoinRequestResponse created = homeService.createJoinRequestByCode(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("home.join_request.create.success"), created, HttpStatus.CREATED));
    }

    @GetMapping("/{homeId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessHome(principal, #homeId)")
    @Operation(summary = "Chi tiết ngôi nhà (chỉ thành viên nhà hoặc ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<HomeResponse>> getHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId
    ) {
        HomeResponse response = homeService.getHome(currentUser, homeId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @PatchMapping("/{homeId}")
    @PreAuthorize("hasRole('ADMIN') or (@homePerm.canManageHome(principal, #homeId) and #request != null and #request.tbCustomerId == null and #request.adminUserId == null)")
    @Operation(summary = "Cập nhật thông tin ngôi nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeResponse>> updateHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody UpdateHomeRequest request
    ) {
        HomeResponse response = homeService.updateHome(currentUser, homeId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.update.success"), response));
    }

    @DeleteMapping("/{homeId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Xóa ngôi nhà (chỉ ROLE_ADMIN)")
    public ResponseEntity<ApiResponse<Void>> deleteHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId
    ) {
        homeService.deleteHome(currentUser, homeId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.delete.success"), null));
    }

    @PostMapping("/{homeId}/regenerate-invite-code")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Tạo mới mã mời vào nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeResponse>> regenerateInviteCode(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId
    ) {
        HomeResponse response = homeService.regenerateInviteCode(currentUser, homeId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.invite_code.regenerate.success"), response));
    }

    @GetMapping("/{homeId}/members")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessHome(principal, #homeId)")
    @Operation(summary = "Danh sách thành viên trong nhà")
    public ResponseEntity<ApiResponse<List<HomeMemberResponse>>> listMembers(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId
    ) {
        List<HomeMemberResponse> members = homeService.listMembers(currentUser, homeId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), members));
    }

    @PostMapping("/{homeId}/members")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Thêm thành viên trực tiếp vào nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeMemberResponse>> addMember(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody AddHomeMemberRequest request
    ) {
        HomeMemberResponse added = homeService.addMember(currentUser, homeId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("home.member.add.success"), added, HttpStatus.CREATED));
    }

    @PatchMapping("/{homeId}/members/{userId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Thay đổi vai trò thành viên trong nhà: ADMIN <-> MEMBER (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeMemberResponse>> updateMemberRole(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateHomeMemberRoleRequest request
    ) {
        HomeMemberResponse updated = homeService.updateMemberRole(currentUser, homeId, userId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.member.update.success"), updated));
    }

    @DeleteMapping("/{homeId}/members/{userId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Xóa thành viên khỏi nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long userId
    ) {
        homeService.removeMember(currentUser, homeId, userId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.member.remove.success"), null));
    }

    @PostMapping("/{homeId}/leave")
    @PreAuthorize("hasRole('USER') and @homePerm.canAccessHome(principal, #homeId)")
    @Operation(summary = "Thành viên tự rời khỏi nhà")
    public ResponseEntity<ApiResponse<Void>> leaveHome(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId
    ) {
        homeService.leaveHome(currentUser, homeId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.leave.success"), null));
    }

    @PostMapping("/{homeId}/join-requests")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "User ngoài nhà gửi yêu cầu xin tham gia nhà theo home_id")
    public ResponseEntity<ApiResponse<HomeJoinRequestResponse>> createJoinRequest(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody(required = false) CreateJoinRequest request
    ) {
        HomeJoinRequestResponse created = homeService.createJoinRequest(currentUser, homeId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("home.join_request.create.success"), created, HttpStatus.CREATED));
    }

    @GetMapping("/{homeId}/join-requests")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Danh sách yêu cầu xin tham gia nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<PageResponse<HomeJoinRequestResponse>>> listHomeJoinRequests(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @RequestParam(required = false) JoinRequestStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PageResponse<HomeJoinRequestResponse> page = homeService.listHomeJoinRequests(currentUser, homeId, status, pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @PostMapping("/{homeId}/join-requests/{requestId}/approve")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Chấp nhận yêu cầu xin tham gia nhà và thêm user làm MEMBER (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeJoinRequestResponse>> approveJoinRequest(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) ReviewJoinRequest request
    ) {
        HomeJoinRequestResponse response = homeService.approveJoinRequest(currentUser, homeId, requestId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.join_request.approve.success"), response));
    }

    @PostMapping("/{homeId}/join-requests/{requestId}/reject")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Từ chối yêu cầu xin tham gia nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<HomeJoinRequestResponse>> rejectJoinRequest(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) ReviewJoinRequest request
    ) {
        HomeJoinRequestResponse response = homeService.rejectJoinRequest(currentUser, homeId, requestId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("home.join_request.reject.success"), response));
    }
}
