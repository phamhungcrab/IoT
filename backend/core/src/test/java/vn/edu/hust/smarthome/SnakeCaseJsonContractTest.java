package vn.edu.hust.smarthome;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.media.Schema;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.config.OpenApiConfig;
import vn.edu.hust.smarthome.controller.AuthController;
import vn.edu.hust.smarthome.controller.DeviceController;
import vn.edu.hust.smarthome.controller.DeviceProvisioningController;
import vn.edu.hust.smarthome.controller.HomeController;
import vn.edu.hust.smarthome.controller.PkiAdminController;
import vn.edu.hust.smarthome.controller.RoomController;
import vn.edu.hust.smarthome.controller.UserController;
import vn.edu.hust.smarthome.dto.auth.AuthTokenResponse;
import vn.edu.hust.smarthome.dto.auth.ChangePasswordRequest;
import vn.edu.hust.smarthome.dto.auth.HomeMembershipDto;
import vn.edu.hust.smarthome.dto.auth.LoginRequest;
import vn.edu.hust.smarthome.dto.auth.LogoutRequest;
import vn.edu.hust.smarthome.dto.auth.RefreshTokenRequest;
import vn.edu.hust.smarthome.dto.auth.RegisterRequest;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.PatchDeviceRequest;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeRequest;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionedDeviceCredentialsResponse;
import vn.edu.hust.smarthome.dto.device.RegisterX509DeviceRequest;
import vn.edu.hust.smarthome.dto.device.RotateDeviceTokenResponse;
import vn.edu.hust.smarthome.dto.device.UpdateDeviceRequest;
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
import vn.edu.hust.smarthome.dto.pki.RevokeCertificateRequest;
import vn.edu.hust.smarthome.dto.pki.RevokedCertificateResponse;
import vn.edu.hust.smarthome.dto.room.CreateRoomRequest;
import vn.edu.hust.smarthome.dto.room.PatchRoomRequest;
import vn.edu.hust.smarthome.dto.room.RoomResponse;
import vn.edu.hust.smarthome.dto.room.UpdateRoomRequest;
import vn.edu.hust.smarthome.dto.user.AdminUpdateUserRequest;
import vn.edu.hust.smarthome.dto.user.CreateUserRequest;
import vn.edu.hust.smarthome.dto.user.UpdateMyProfileRequest;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.GlobalExceptionHandler;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.AuthService;
import vn.edu.hust.smarthome.service.DeviceProvisioningService;
import vn.edu.hust.smarthome.service.DeviceService;
import vn.edu.hust.smarthome.service.HomeService;
import vn.edu.hust.smarthome.service.RoomService;
import vn.edu.hust.smarthome.service.TelemetryQueryService;
import vn.edu.hust.smarthome.service.ThingsboardService;
import vn.edu.hust.smarthome.service.UserService;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SnakeCaseJsonContractTest {

    private static final Pattern SNAKE_CASE_KEY = Pattern.compile("^[a-z0-9]+(_[a-z0-9]+)*$");

    private final JsonMapper defaultMapper = new JsonMapper();
    private final JsonMapper snakeCaseMapper = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build();

    @Test
    void allRequestDtos_BindSnakeCaseAndRejectCamelCase() throws Exception {
        for (JsonMapper mapper : List.of(defaultMapper, snakeCaseMapper)) {
            RegisterRequest reg = mapper.readValue("""
                    {"username":"u1","email":"u1@example.com","password":"Password@123","full_name":"User One"}
                    """, RegisterRequest.class);
            assertEquals("User One", reg.getFullName());

            RegisterRequest regCamel = mapper.readValue("""
                    {"username":"u1","email":"u1@example.com","password":"Password@123","fullName":"Camel"}
                    """, RegisterRequest.class);
            assertNull(regCamel.getFullName());

            LoginRequest loginSnake = mapper.readValue(
                    """
                    {"username_or_email":"owner","password":"secret"}
                    """, LoginRequest.class);
            assertEquals("owner", loginSnake.getUsernameOrEmail());
            assertEquals("owner", mapper.readValue("""
                    {"username":"owner","password":"secret"}
                    """, LoginRequest.class).getUsernameOrEmail());
            assertEquals("owner@example.com", mapper.readValue("""
                    {"email":"owner@example.com","password":"secret"}
                    """, LoginRequest.class).getUsernameOrEmail());
            assertNull(mapper.readValue("""
                    {"usernameOrEmail":"owner","password":"secret"}
                    """, LoginRequest.class).getUsernameOrEmail());

            RefreshTokenRequest refresh = mapper.readValue(
                    """
                    {"refresh_token":"rt-123"}
                    """, RefreshTokenRequest.class);
            assertEquals("rt-123", refresh.getRefreshToken());
            assertNull(mapper.readValue("""
                    {"refreshToken":"rt-123"}
                    """, RefreshTokenRequest.class).getRefreshToken());

            LogoutRequest logout = mapper.readValue(
                    """
                    {"refresh_token":"rt-123","logout_all":true}
                    """, LogoutRequest.class);
            assertEquals("rt-123", logout.getRefreshToken());
            assertEquals(Boolean.TRUE, logout.getLogoutAll());
            LogoutRequest logoutCamel = mapper.readValue(
                    """
                    {"refreshToken":"rt-123","logoutAll":true}
                    """, LogoutRequest.class);
            assertNull(logoutCamel.getRefreshToken());
            assertNull(logoutCamel.getLogoutAll());

            ChangePasswordRequest changePwd = mapper.readValue(
                    """
                    {"current_password":"old","new_password":"new-password-123"}
                    """, ChangePasswordRequest.class);
            assertEquals("old", changePwd.getCurrentPassword());
            assertEquals("new-password-123", changePwd.getNewPassword());
            ChangePasswordRequest changePwdCamel = mapper.readValue(
                    """
                    {"currentPassword":"old","newPassword":"new-password-123"}
                    """, ChangePasswordRequest.class);
            assertNull(changePwdCamel.getCurrentPassword());
            assertNull(changePwdCamel.getNewPassword());

            ProvisionChallengeRequest challenge = mapper.readValue("""
                    {"serial_number":"node-a"}
                    """, ProvisionChallengeRequest.class);
            assertEquals("node-a", challenge.getSerialNumber());
            assertNull(mapper.readValue("""
                    {"serialNumber":"node-a"}
                    """, ProvisionChallengeRequest.class).getSerialNumber());

            RegisterX509DeviceRequest regX509 = mapper.readValue("""
                    {
                      "device_name": "Node A",
                      "room_id": 2,
                      "nonce": "abc",
                      "device_cert": "PEM",
                      "intermediate_cert": "INTER",
                      "signature": "SIG"
                    }
                    """, RegisterX509DeviceRequest.class);
            assertEquals("Node A", regX509.getDeviceName());
            assertEquals(2L, regX509.getRoomId());
            assertEquals("PEM", regX509.getDeviceCert());
            assertEquals("INTER", regX509.getIntermediateCert());
            RegisterX509DeviceRequest regX509Camel = mapper.readValue("""
                    {"deviceName":"Node A","roomId":2,"deviceCert":"PEM","intermediateCert":"INTER"}
                    """, RegisterX509DeviceRequest.class);
            assertNull(regX509Camel.getDeviceName());
            assertNull(regX509Camel.getRoomId());
            assertNull(regX509Camel.getDeviceCert());
            assertNull(regX509Camel.getIntermediateCert());

            RevokeCertificateRequest revokeReq = mapper.readValue("""
                    {
                      "cert_serial_number": "AABB",
                      "cert_level": "INTERMEDIATE_CA",
                      "device_serial_number": "node-a",
                      "subject_dn": "CN=node-a",
                      "reason": "Leak",
                      "unbind_active_devices": true
                    }
                    """, RevokeCertificateRequest.class);
            assertEquals("AABB", revokeReq.getCertSerialNumber());
            assertEquals(RevokedCertLevel.INTERMEDIATE_CA, revokeReq.getCertLevel());
            assertEquals("node-a", revokeReq.getDeviceSerialNumber());
            assertEquals(Boolean.TRUE, revokeReq.getUnbindActiveDevices());
            RevokeCertificateRequest revokeCamel = mapper.readValue("""
                    {"certSerialNumber":"AABB","certLevel":"DEVICE","deviceSerialNumber":"node-a","unbindActiveDevices":true}
                    """, RevokeCertificateRequest.class);
            assertNull(revokeCamel.getCertSerialNumber());
            assertNull(revokeCamel.getCertLevel());
            assertNull(revokeCamel.getDeviceSerialNumber());
            assertNull(revokeCamel.getUnbindActiveDevices());

            UpdateDeviceRequest update = mapper.readValue("""
                    {
                      "room_id": 3,
                      "name": "Node C Updated"
                    }
                    """, UpdateDeviceRequest.class);
            assertEquals(3L, update.getRoomId());
            assertEquals("Node C Updated", update.getName());

            UpdateDeviceRequest updateCamel = mapper.readValue("""
                    {
                      "roomId": 3,
                      "name": "Node C Updated"
                    }
                    """, UpdateDeviceRequest.class);
            assertNull(updateCamel.getRoomId());

            PatchDeviceRequest patch = mapper.readValue("""
                    {
                      "room_id": 4,
                      "clear_room": true,
                      "name": "Node C Patched"
                    }
                    """, PatchDeviceRequest.class);
            assertEquals(4L, patch.getRoomId());
            assertEquals(Boolean.TRUE, patch.getClearRoom());

            PatchDeviceRequest patchCamel = mapper.readValue("""
                    {
                      "roomId": 4,
                      "clearRoom": true
                    }
                    """, PatchDeviceRequest.class);
            assertNull(patchCamel.getRoomId());
            assertNull(patchCamel.getClearRoom());

            CreateUserRequest createUser = mapper.readValue("""
                    {
                      "username": "newbie",
                      "email": "newbie@example.com",
                      "password": "Password@123",
                      "full_name": "New User",
                      "system_role": "ROLE_USER",
                      "is_active": true
                    }
                    """, CreateUserRequest.class);
            assertEquals("New User", createUser.getFullName());
            assertEquals(SystemRole.ROLE_USER, createUser.getSystemRole());
            assertEquals(Boolean.TRUE, createUser.getIsActive());
            CreateUserRequest createUserCamel = mapper.readValue("""
                    {
                      "username": "newbie",
                      "email": "newbie@example.com",
                      "password": "Password@123",
                      "fullName": "New User",
                      "systemRole": "ROLE_USER",
                      "isActive": true
                    }
                    """, CreateUserRequest.class);
            assertNull(createUserCamel.getFullName());
            assertNull(createUserCamel.getSystemRole());
            assertNull(createUserCamel.getIsActive());

            AdminUpdateUserRequest adminUpdateUser = mapper.readValue("""
                    {"full_name":"Updated","system_role":"ROLE_USER","is_active":false}
                    """, AdminUpdateUserRequest.class);
            assertEquals("Updated", adminUpdateUser.getFullName());
            assertEquals(SystemRole.ROLE_USER, adminUpdateUser.getSystemRole());
            assertEquals(Boolean.FALSE, adminUpdateUser.getIsActive());
            assertNull(mapper.readValue("""
                    {"fullName":"Updated","systemRole":"ROLE_USER","isActive":false}
                    """, AdminUpdateUserRequest.class).getFullName());

            UpdateMyProfileRequest myProfile = mapper.readValue("""
                    {"full_name":"Me","email":"me@example.com"}
                    """, UpdateMyProfileRequest.class);
            assertEquals("Me", myProfile.getFullName());
            assertNull(mapper.readValue("""
                    {"fullName":"Me"}
                    """, UpdateMyProfileRequest.class).getFullName());

            CreateHomeRequest createHome = mapper.readValue("""
                    {
                      "name": "Villa",
                      "address": "Hanoi",
                      "tb_customer_id": "tb-cust-1",
                      "admin_user_id": 2,
                      "member_user_ids": [3, 4]
                    }
                    """, CreateHomeRequest.class);
            assertEquals("tb-cust-1", createHome.getTbCustomerId());
            assertEquals(2L, createHome.getAdminUserId());
            assertEquals(List.of(3L, 4L), createHome.getMemberUserIds());
            CreateHomeRequest createHomeCamel = mapper.readValue("""
                    {"name":"Villa","tbCustomerId":"tb-cust-1","adminUserId":2,"memberUserIds":[3]}
                    """, CreateHomeRequest.class);
            assertNull(createHomeCamel.getTbCustomerId());
            assertNull(createHomeCamel.getAdminUserId());
            assertNull(createHomeCamel.getMemberUserIds());

            UpdateHomeRequest updateHome = mapper.readValue("""
                    {"name":"Villa 2","tb_customer_id":"tb-2","admin_user_id":5}
                    """, UpdateHomeRequest.class);
            assertEquals("tb-2", updateHome.getTbCustomerId());
            assertEquals(5L, updateHome.getAdminUserId());
            assertNull(mapper.readValue("""
                    {"tbCustomerId":"tb-2","adminUserId":5}
                    """, UpdateHomeRequest.class).getAdminUserId());

            AddHomeMemberRequest addMember = mapper.readValue("""
                    {"user_id":7,"username_or_email":"u7","home_role":"ADMIN"}
                    """, AddHomeMemberRequest.class);
            assertEquals(7L, addMember.getUserId());
            assertEquals("u7", addMember.getUsernameOrEmail());
            assertEquals(HomeRole.ADMIN, addMember.getHomeRole());
            assertNull(mapper.readValue("""
                    {"userId":7,"usernameOrEmail":"u7","homeRole":"ADMIN"}
                    """, AddHomeMemberRequest.class).getUserId());

            UpdateHomeMemberRoleRequest updateRole = mapper.readValue("""
                    {"home_role":"MEMBER"}
                    """, UpdateHomeMemberRoleRequest.class);
            assertEquals(HomeRole.MEMBER, updateRole.getHomeRole());
            assertNull(mapper.readValue("""
                    {"homeRole":"MEMBER"}
                    """, UpdateHomeMemberRoleRequest.class).getHomeRole());

            CreateJoinRequestByCodeRequest joinByCode = mapper.readValue("""
                    {"invite_code":"ABCD1234","message":"Cho mình vào nhà"}
                    """, CreateJoinRequestByCodeRequest.class);
            assertEquals("ABCD1234", joinByCode.getInviteCode());
            assertNull(mapper.readValue("""
                    {"inviteCode":"ABCD1234"}
                    """, CreateJoinRequestByCodeRequest.class).getInviteCode());

            ReviewJoinRequest reviewJoin = mapper.readValue("""
                    {"review_note":"OK"}
                    """, ReviewJoinRequest.class);
            assertEquals("OK", reviewJoin.getReviewNote());
            assertNull(mapper.readValue("""
                    {"reviewNote":"OK"}
                    """, ReviewJoinRequest.class).getReviewNote());

            CreateRoomRequest createRoom = mapper.readValue("""
                    {"name":"Phòng Ngủ","description":"Tầng 2"}
                    """, CreateRoomRequest.class);
            assertEquals("Phòng Ngủ", createRoom.getName());
            assertEquals("Tầng 2", createRoom.getDescription());

            UpdateRoomRequest updateRoom = mapper.readValue("""
                    {"name":"Phòng Khách","description":"Tầng 1"}
                    """, UpdateRoomRequest.class);
            assertEquals("Phòng Khách", updateRoom.getName());
            assertEquals("Tầng 1", updateRoom.getDescription());

            PatchRoomRequest patchRoom = mapper.readValue("""
                    {"name":"Phòng Bếp","description":"Tầng 1","clear_description":true}
                    """, PatchRoomRequest.class);
            assertEquals("Phòng Bếp", patchRoom.getName());
            assertEquals("Tầng 1", patchRoom.getDescription());
            assertEquals(Boolean.TRUE, patchRoom.getClearDescription());

            PatchRoomRequest patchRoomCamel = mapper.readValue("""
                    {"clearDescription":true}
                    """, PatchRoomRequest.class);
            assertNull(patchRoomCamel.getClearDescription());
        }
    }

    @Test
    void allResponseDtosWrappedInApiResponse_SerializeEveryKeyInSnakeCase() throws Exception {
        AuthTokenResponse tokenResponse = sampleAuthTokenResponse();
        DeviceResponse deviceResponse = DeviceResponse.builder()
                .id("node-a")
                .homeId(1L)
                .roomId(1L)
                .roomName("Phòng Khách")
                .name("ESP32 Node A")
                .tbDeviceId("a1b2c3d4-0000-0000-0000-00000000000a")
                .tbDeviceName("node-a")
                .serialNumber("node-a")
                .modelCode("ENV_NODE_V1")
                .certSerialNumber("AABB1122")
                .deviceType(DeviceType.ENVIRONMENT)
                .connectionStatus(ConnectionStatus.ONLINE)
                .clientAttributes(Map.of("firmware_version", "1.0.0"))
                .latestTelemetry(Map.of("temperature_c", 29.4, "lamp_on", true))
                .lastTelemetryTs(Instant.parse("2026-12-13T13:29:55Z"))
                .lastSeenAt(Instant.parse("2026-12-13T13:29:55Z"))
                .provisionedAt(Instant.parse("2026-12-13T10:45:00Z"))
                .createdAt(Instant.parse("2026-12-13T10:45:00Z"))
                .updatedAt(Instant.parse("2026-12-13T13:29:55Z"))
                .build();
        PageResponse<DeviceResponse> pageResponse = PageResponse.<DeviceResponse>builder()
                .items(List.of(deviceResponse))
                .page(0)
                .size(20)
                .totalElements(1L)
                .totalPages(1)
                .hasNext(false)
                .build();
        ApiResponse<Void> errorResponse = ApiResponse.<Void>builder()
                .success(false)
                .code(403)
                .error("Forbidden")
                .traceId("0123456789abcdef0123456789abcdef")
                .timestamp(Instant.parse("2026-12-13T13:30:00Z"))
                .build();

        for (JsonMapper mapper : List.of(defaultMapper, snakeCaseMapper)) {
            JsonNode authTree = mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", tokenResponse)));
            assertAllKeysSnakeCase(authTree);
            assertEquals("Bearer", authTree.at("/data/token_type").asText());
            assertEquals("access-123", authTree.at("/data/access_token").asText());
            assertEquals("refresh-123", authTree.at("/data/refresh_token").asText());
            assertEquals(900, authTree.at("/data/expires_in_seconds").asInt());
            assertEquals("Chủ Nhà", authTree.at("/data/user/full_name").asText());
            assertEquals("ROLE_USER", authTree.at("/data/user/system_role").asText());
            assertTrue(authTree.at("/data/user/is_active").asBoolean());
            assertEquals(1, authTree.at("/data/user/homes/0/home_id").asInt());
            assertEquals("ADMIN", authTree.at("/data/user/homes/0/home_role").asText());

            HomeResponse homeResponse = HomeResponse.builder()
                    .id(1L)
                    .name("Nhà Nhóm 9")
                    .address("HUST")
                    .primaryAdmin(UserSummaryResponse.builder()
                            .id(2L).username("owner").email("owner@smarthome.local").fullName("Chủ Nhà").build())
                    .inviteCode("ABCD1234")
                    .tbCustomerId("cust-1")
                    .myHomeRole(HomeRole.ADMIN)
                    .memberCount(2)
                    .roomCount(2)
                    .deviceCount(2)
                    .createdAt(Instant.parse("2026-12-13T10:45:00Z"))
                    .updatedAt(Instant.parse("2026-12-13T10:45:00Z"))
                    .build();
            HomeLookupResponse lookupResponse = HomeLookupResponse.builder()
                    .id(1L).name("Nhà Nhóm 9").primaryAdminName("Chủ Nhà")
                    .alreadyMember(false).hasPendingRequest(true).build();
            HomeMemberResponse memberResponse = HomeMemberResponse.builder()
                    .id(10L).homeId(1L).userId(3L).username("member").email("member@smarthome.local")
                    .fullName("Thành Viên").homeRole(HomeRole.MEMBER)
                    .joinedAt(Instant.parse("2026-12-13T10:45:00Z")).build();
            HomeJoinRequestResponse joinReqResponse = HomeJoinRequestResponse.builder()
                    .id(5L).homeId(1L).homeName("Nhà Nhóm 9")
                    .user(UserSummaryResponse.builder()
                            .id(4L).username("outsider").email("o@example.com").fullName("Outsider").build())
                    .status(JoinRequestStatus.PENDING)
                    .message("Xin vào")
                    .reviewNote(null)
                    .reviewedBy(null)
                    .reviewedAt(null)
                    .createdAt(Instant.parse("2026-12-13T10:45:00Z"))
                    .updatedAt(Instant.parse("2026-12-13T10:45:00Z"))
                    .build();

            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", homeResponse))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", lookupResponse))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", memberResponse))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", joinReqResponse))));

            RoomResponse roomResponse = RoomResponse.builder()
                    .id(1L)
                    .homeId(1L)
                    .name("Phòng Khách")
                    .description("Khu vực Node A")
                    .deviceCount(2L)
                    .createdAt(Instant.parse("2026-12-15T06:00:00Z"))
                    .updatedAt(Instant.parse("2026-12-15T06:10:00Z"))
                    .build();
            JsonNode roomTree = mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", roomResponse)));
            assertAllKeysSnakeCase(roomTree);
            assertEquals(1L, roomTree.at("/data/home_id").asLong());
            assertEquals(2L, roomTree.at("/data/device_count").asLong());
            assertTrue(roomTree.at("/data").has("created_at"));
            assertTrue(roomTree.at("/data").has("updated_at"));

            ProvisionChallengeResponse chalResp = ProvisionChallengeResponse.builder()
                    .nonce("abc").expiresInSeconds(180).build();
            ProvisionedDeviceCredentialsResponse provResp = ProvisionedDeviceCredentialsResponse.builder()
                    .deviceId("d1").tbDeviceId("tb1").serialNumber("node-a").modelCode("ENV_NODE_V1")
                    .deviceType(DeviceType.ENVIRONMENT).mqttHost("mqtt.local").mqttPort(1883).accessToken("tok").build();
            RotateDeviceTokenResponse rotResp = RotateDeviceTokenResponse.builder()
                    .deviceId("d1").tbDeviceId("tb1").mqttHost("mqtt.local").mqttPort(1883)
                    .accessToken("tok2").rotatedAt(Instant.parse("2026-12-14T10:00:00Z")).build();
            RevokedCertificateResponse revResp = RevokedCertificateResponse.builder()
                    .certSerialNumber("AA").certLevel(RevokedCertLevel.INTERMEDIATE_CA)
                    .deviceSerialNumber("node-a").subjectDn("CN=node-a").reason("Leak")
                    .revokedBy(1L).revokedAt(Instant.parse("2026-12-14T10:00:00Z")).unboundDeviceCount(1).build();
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", chalResp))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", provResp))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", rotResp))));
            assertAllKeysSnakeCase(mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", revResp))));

            JsonNode pageTree = mapper.readTree(mapper.writeValueAsString(ApiResponse.success("OK", pageResponse)));
            assertAllKeysSnakeCase(pageTree);
            assertEquals(1, pageTree.at("/data/total_elements").asInt());
            assertEquals(1, pageTree.at("/data/total_pages").asInt());
            assertFalse(pageTree.at("/data/has_next").asBoolean());
            assertEquals("node-a", pageTree.at("/data/items/0/tb_device_name").asText());
            assertEquals("ENVIRONMENT", pageTree.at("/data/items/0/device_type").asText());
            assertEquals("ONLINE", pageTree.at("/data/items/0/connection_status").asText());

            JsonNode errTree = mapper.readTree(mapper.writeValueAsString(errorResponse));
            assertAllKeysSnakeCase(errTree);
            assertTrue(errTree.has("trace_id"));
            assertFalse(errTree.has("traceId"));
        }
    }

    @Test
    void openApiModelResolver_GeneratesSnakeCaseSchemas() {
        ModelResolver resolver = new OpenApiConfig().modelResolver(snakeCaseMapper);
        ModelConverters converters = new ModelConverters();
        converters.addConverter(resolver);

        List<Class<?>> apiClasses = List.of(
                RegisterRequest.class,
                LoginRequest.class,
                RefreshTokenRequest.class,
                LogoutRequest.class,
                ChangePasswordRequest.class,
                AuthTokenResponse.class,
                UserProfileResponse.class,
                HomeMembershipDto.class,
                ProvisionChallengeRequest.class,
                ProvisionChallengeResponse.class,
                RegisterX509DeviceRequest.class,
                ProvisionedDeviceCredentialsResponse.class,
                RotateDeviceTokenResponse.class,
                RevokeCertificateRequest.class,
                RevokedCertificateResponse.class,
                UpdateDeviceRequest.class,
                PatchDeviceRequest.class,
                DeviceResponse.class,
                CreateUserRequest.class,
                AdminUpdateUserRequest.class,
                UpdateMyProfileRequest.class,
                UserSummaryResponse.class,
                CreateHomeRequest.class,
                UpdateHomeRequest.class,
                HomeResponse.class,
                HomeLookupResponse.class,
                AddHomeMemberRequest.class,
                UpdateHomeMemberRoleRequest.class,
                HomeMemberResponse.class,
                CreateJoinRequest.class,
                CreateJoinRequestByCodeRequest.class,
                ReviewJoinRequest.class,
                HomeJoinRequestResponse.class,
                CreateRoomRequest.class,
                UpdateRoomRequest.class,
                PatchRoomRequest.class,
                RoomResponse.class,
                PageResponse.class,
                ApiResponse.class
        );

        for (Class<?> clazz : apiClasses) {
            Map<String, Schema> schemas = converters.readAll(clazz);
            assertFalse(schemas.isEmpty(), "Expected schemas for " + clazz.getSimpleName());
            schemas.values().forEach(schema -> {
                if (schema.getProperties() != null) {
                    for (Object keyObj : schema.getProperties().keySet()) {
                        String propName = String.valueOf(keyObj);
                        assertTrue(
                                SNAKE_CASE_KEY.matcher(propName).matches(),
                                "OpenAPI property not snake_case on " + schema.getName() + ": " + propName
                        );
                    }
                }
            });
        }
    }

    @Test
    void standaloneMockMvc_ValidationErrorsAndResponsesUseSnakeCase() throws Exception {
        AuthService authService = mock(AuthService.class);
        DeviceService deviceService = mock(DeviceService.class);
        DeviceProvisioningService deviceProvisioningService = mock(DeviceProvisioningService.class);
        UserService userService = mock(UserService.class);
        HomeService homeService = mock(HomeService.class);
        RoomService roomService = mock(RoomService.class);
        when(authService.login(any(LoginRequest.class))).thenReturn(sampleAuthTokenResponse());

        HandlerMethodArgumentResolver principalResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.getParameterType().equals(UserPrincipal.class);
            }

            @Override
            public Object resolveArgument(
                    MethodParameter parameter,
                    ModelAndViewContainer mavContainer,
                    NativeWebRequest webRequest,
                    WebDataBinderFactory binderFactory
            ) {
                return null;
            }
        };

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new AuthController(authService),
                        new DeviceController(deviceService, deviceProvisioningService, mock(TelemetryQueryService.class)),
                        new DeviceProvisioningController(deviceProvisioningService),
                        new PkiAdminController(deviceProvisioningService, mock(ThingsboardService.class)),
                        new UserController(userService, homeService),
                        new HomeController(homeService),
                        new RoomController(roomService)
                )
                .setCustomArgumentResolvers(principalResolver)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(snakeCaseMapper))
                .build();

        // Validation error on RegisterRequest reports full_name, not fullName
        mockMvc.perform(post("/smarthome/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "ab",
                                  "email": "not-an-email",
                                  "password": "123",
                                  "full_name": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.error", containsString("full_name")))
                .andExpect(jsonPath("$.error", not(containsString("fullName"))));

        // Validation error on RegisterX509DeviceRequest reports snake_case field names
        mockMvc.perform(post("/smarthome/api/v1/homes/1/devices/register-x509")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error", containsString("device_name")))
                .andExpect(jsonPath("$.error", containsString("device_cert")))
                .andExpect(jsonPath("$.error", not(containsString("deviceName"))))
                .andExpect(jsonPath("$.error", not(containsString("deviceCert"))));

        // Validation error on CreateHomeRequest reports snake_case field names
        mockMvc.perform(post("/smarthome/api/v1/homes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error", containsString("admin_user_id")))
                .andExpect(jsonPath("$.error", not(containsString("adminUserId"))));

        // Validation error on CreateRoomRequest reports snake_case field names
        mockMvc.perform(post("/smarthome/api/v1/homes/1/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error", containsString("name")));

        // Login with snake_case body returns snake_case response
        mockMvc.perform(post("/smarthome/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "owner",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token_type").value("Bearer"))
                .andExpect(jsonPath("$.data.access_token").value("access-123"))
                .andExpect(jsonPath("$.data.refresh_token").value("refresh-123"))
                .andExpect(jsonPath("$.data.expires_in_seconds").value(900))
                .andExpect(jsonPath("$.data.user.full_name").value("Chủ Nhà"))
                .andExpect(jsonPath("$.data.user.system_role").value("ROLE_USER"))
                .andExpect(jsonPath("$.data.user.is_active").value(true))
                .andExpect(jsonPath("$.data.user.homes[0].home_id").value(1))
                .andExpect(jsonPath("$.data.user.homes[0].home_name").value("Nhà Nhóm 9"))
                .andExpect(jsonPath("$.data.user.homes[0].home_role").value("ADMIN"));
    }

    private static AuthTokenResponse sampleAuthTokenResponse() {
        return AuthTokenResponse.builder()
                .tokenType("Bearer")
                .accessToken("access-123")
                .refreshToken("refresh-123")
                .expiresInSeconds(900L)
                .user(UserProfileResponse.builder()
                        .id(2L)
                        .username("owner")
                        .email("owner@smarthome.local")
                        .fullName("Chủ Nhà")
                        .systemRole(SystemRole.ROLE_USER)
                        .isActive(true)
                        .createdAt(Instant.parse("2026-12-13T10:45:00Z"))
                        .homes(List.of(HomeMembershipDto.builder()
                                .homeId(1L)
                                .homeName("Nhà Nhóm 9")
                                .homeRole(HomeRole.ADMIN)
                                .build()))
                        .build())
                .build();
    }

    private static void assertAllKeysSnakeCase(JsonNode node) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> {
                String key = entry.getKey();
                assertTrue(SNAKE_CASE_KEY.matcher(key).matches(), "Expected snake_case key but found: " + key);
                assertAllKeysSnakeCase(entry.getValue());
            });
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                assertAllKeysSnakeCase(child);
            }
        }
    }
}
