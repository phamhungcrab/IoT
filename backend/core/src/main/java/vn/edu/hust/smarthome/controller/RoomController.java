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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.room.CreateRoomRequest;
import vn.edu.hust.smarthome.dto.room.PatchRoomRequest;
import vn.edu.hust.smarthome.dto.room.RoomResponse;
import vn.edu.hust.smarthome.dto.room.UpdateRoomRequest;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.room.RoomService;

@RestController
@RequestMapping("/smarthome/api/v1/homes/{homeId}/rooms")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Rooms", description = "API quản lý phòng (Room CRUD) trong ngôi nhà")
public class RoomController {

    private final RoomService roomService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessHome(principal, #homeId)")
    @Operation(summary = "Danh sách phòng trong ngôi nhà (có phân trang và tìm kiếm theo keyword)")
    public ResponseEntity<ApiResponse<PageResponse<RoomResponse>>> listRooms(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PageResponse<RoomResponse> page = roomService.listRooms(currentUser, homeId, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_list_success"), page));
    }

    @GetMapping("/{roomId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canAccessHome(principal, #homeId)")
    @Operation(summary = "Lấy chi tiết phòng theo ID trong phạm vi ngôi nhà")
    public ResponseEntity<ApiResponse<RoomResponse>> getRoom(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long roomId
    ) {
        RoomResponse response = roomService.getRoom(currentUser, homeId, roomId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("common.get_info_success"), response));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Tạo phòng mới trong ngôi nhà (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<RoomResponse>> createRoom(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @Valid @RequestBody CreateRoomRequest request
    ) {
        RoomResponse created = roomService.createRoom(currentUser, homeId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(I18nMessages.msg("room.create.success"), created, HttpStatus.CREATED));
    }

    @PutMapping("/{roomId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Cập nhật toàn phần thông tin phòng (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<RoomResponse>> updateRoom(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long roomId,
            @Valid @RequestBody UpdateRoomRequest request
    ) {
        RoomResponse updated = roomService.updateRoom(currentUser, homeId, roomId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("room.update.success"), updated));
    }

    @PatchMapping("/{roomId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Cập nhật từng phần tên hoặc mô tả phòng (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<RoomResponse>> patchRoom(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long roomId,
            @Valid @RequestBody PatchRoomRequest request
    ) {
        RoomResponse updated = roomService.patchRoom(currentUser, homeId, roomId, request);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("room.update.success"), updated));
    }

    @DeleteMapping("/{roomId}")
    @PreAuthorize("hasRole('ADMIN') or @homePerm.canManageHome(principal, #homeId)")
    @Operation(summary = "Xóa phòng và gỡ gán phòng khỏi các thiết bị liên kết (ROLE_ADMIN hoặc Home ADMIN)")
    public ResponseEntity<ApiResponse<Void>> deleteRoom(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable Long homeId,
            @PathVariable Long roomId
    ) {
        roomService.deleteRoom(currentUser, homeId, roomId);
        return ResponseEntity.ok(ApiResponse.success(I18nMessages.msg("room.delete.success"), null));
    }
}
