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
import vn.edu.hust.smarthome.dto.auth.AuthTokenResponse;
import vn.edu.hust.smarthome.dto.auth.ChangePasswordRequest;
import vn.edu.hust.smarthome.dto.auth.HomeMembershipDto;
import vn.edu.hust.smarthome.dto.auth.LoginRequest;
import vn.edu.hust.smarthome.dto.auth.LogoutRequest;
import vn.edu.hust.smarthome.dto.auth.RefreshTokenRequest;
import vn.edu.hust.smarthome.dto.auth.RegisterRequest;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.CreateDeviceRequest;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.PatchDeviceRequest;
import vn.edu.hust.smarthome.dto.device.UpdateDeviceRequest;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.GlobalExceptionHandler;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.AuthService;
import vn.edu.hust.smarthome.service.DeviceService;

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

            CreateDeviceRequest create = mapper.readValue("""
                    {
                      "id": "node-c",
                      "home_id": 1,
                      "room_id": 2,
                      "name": "Node C",
                      "tb_device_id": "tb-id",
                      "tb_device_name": "tb-name",
                      "device_type": "ENVIRONMENT"
                    }
                    """, CreateDeviceRequest.class);
            assertEquals(1L, create.getHomeId());
            assertEquals(2L, create.getRoomId());
            assertEquals("tb-id", create.getTbDeviceId());
            assertEquals("tb-name", create.getTbDeviceName());
            assertEquals(DeviceType.ENVIRONMENT, create.getDeviceType());

            CreateDeviceRequest createCamel = mapper.readValue("""
                    {
                      "id": "node-c",
                      "homeId": 1,
                      "roomId": 2,
                      "name": "Node C",
                      "tbDeviceId": "tb-id",
                      "tbDeviceName": "tb-name",
                      "deviceType": "ENVIRONMENT"
                    }
                    """, CreateDeviceRequest.class);
            assertNull(createCamel.getHomeId());
            assertNull(createCamel.getRoomId());
            assertNull(createCamel.getTbDeviceId());
            assertNull(createCamel.getTbDeviceName());
            assertNull(createCamel.getDeviceType());

            UpdateDeviceRequest update = mapper.readValue("""
                    {
                      "room_id": 3,
                      "name": "Node C Updated",
                      "tb_device_id": "tb-id-2",
                      "tb_device_name": "tb-name-2",
                      "device_type": "SECURITY"
                    }
                    """, UpdateDeviceRequest.class);
            assertEquals(3L, update.getRoomId());
            assertEquals("tb-id-2", update.getTbDeviceId());
            assertEquals("tb-name-2", update.getTbDeviceName());
            assertEquals(DeviceType.SECURITY, update.getDeviceType());

            UpdateDeviceRequest updateCamel = mapper.readValue("""
                    {
                      "roomId": 3,
                      "name": "Node C Updated",
                      "tbDeviceId": "tb-id-2",
                      "tbDeviceName": "tb-name-2",
                      "deviceType": "SECURITY"
                    }
                    """, UpdateDeviceRequest.class);
            assertNull(updateCamel.getRoomId());
            assertNull(updateCamel.getTbDeviceId());
            assertNull(updateCamel.getTbDeviceName());
            assertNull(updateCamel.getDeviceType());

            PatchDeviceRequest patch = mapper.readValue("""
                    {
                      "room_id": 4,
                      "clear_room": true,
                      "name": "Node C Patched",
                      "tb_device_id": "tb-id-3",
                      "tb_device_name": "tb-name-3",
                      "device_type": "ENVIRONMENT"
                    }
                    """, PatchDeviceRequest.class);
            assertEquals(4L, patch.getRoomId());
            assertEquals(Boolean.TRUE, patch.getClearRoom());
            assertEquals("tb-id-3", patch.getTbDeviceId());
            assertEquals("tb-name-3", patch.getTbDeviceName());
            assertEquals(DeviceType.ENVIRONMENT, patch.getDeviceType());

            PatchDeviceRequest patchCamel = mapper.readValue("""
                    {
                      "roomId": 4,
                      "clearRoom": true,
                      "tbDeviceId": "tb-id-3",
                      "tbDeviceName": "tb-name-3",
                      "deviceType": "ENVIRONMENT"
                    }
                    """, PatchDeviceRequest.class);
            assertNull(patchCamel.getRoomId());
            assertNull(patchCamel.getClearRoom());
            assertNull(patchCamel.getTbDeviceId());
            assertNull(patchCamel.getTbDeviceName());
            assertNull(patchCamel.getDeviceType());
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
                .deviceType(DeviceType.ENVIRONMENT)
                .connectionStatus(ConnectionStatus.ONLINE)
                .clientAttributes(Map.of("firmware_version", "1.0.0"))
                .latestTelemetry(Map.of("temperature_c", 29.4, "lamp_on", true))
                .lastTelemetryTs(Instant.parse("2026-12-13T13:29:55Z"))
                .lastSeenAt(Instant.parse("2026-12-13T13:29:55Z"))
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
            assertEquals("OWNER", authTree.at("/data/user/homes/0/home_role").asText());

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
                CreateDeviceRequest.class,
                UpdateDeviceRequest.class,
                PatchDeviceRequest.class,
                DeviceResponse.class,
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
                .standaloneSetup(new AuthController(authService), new DeviceController(deviceService))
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

        // Validation error on CreateDeviceRequest reports snake_case field names
        mockMvc.perform(post("/smarthome/api/v1/devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error", containsString("home_id")))
                .andExpect(jsonPath("$.error", containsString("tb_device_id")))
                .andExpect(jsonPath("$.error", containsString("tb_device_name")))
                .andExpect(jsonPath("$.error", containsString("device_type")))
                .andExpect(jsonPath("$.error", not(containsString("homeId"))))
                .andExpect(jsonPath("$.error", not(containsString("tbDeviceId"))));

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
                .andExpect(jsonPath("$.data.user.homes[0].home_role").value("OWNER"));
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
                                .homeRole(HomeRole.OWNER)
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
