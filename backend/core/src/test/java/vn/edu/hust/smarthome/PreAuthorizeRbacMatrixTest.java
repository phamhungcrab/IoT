package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.controller.AuthController;
import vn.edu.hust.smarthome.controller.DeviceController;
import vn.edu.hust.smarthome.controller.DeviceProvisioningController;
import vn.edu.hust.smarthome.controller.HomeController;
import vn.edu.hust.smarthome.controller.PkiAdminController;
import vn.edu.hust.smarthome.controller.RoomController;
import vn.edu.hust.smarthome.controller.UserController;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionedDeviceCredentialsResponse;
import vn.edu.hust.smarthome.dto.device.RotateDeviceTokenResponse;
import vn.edu.hust.smarthome.dto.home.HomeJoinRequestResponse;
import vn.edu.hust.smarthome.dto.home.HomeLookupResponse;
import vn.edu.hust.smarthome.dto.home.HomeMemberResponse;
import vn.edu.hust.smarthome.dto.home.HomeResponse;
import vn.edu.hust.smarthome.dto.pki.RevokedCertificateResponse;
import vn.edu.hust.smarthome.dto.room.RoomResponse;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.GlobalExceptionHandler;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.RestAccessDeniedHandler;
import vn.edu.hust.smarthome.security.RestAuthenticationEntryPoint;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.AuthService;
import vn.edu.hust.smarthome.service.DeviceProvisioningService;
import vn.edu.hust.smarthome.service.DeviceService;
import vn.edu.hust.smarthome.service.HomeService;
import vn.edu.hust.smarthome.service.RoomService;
import vn.edu.hust.smarthome.service.TelemetryQueryService;
import vn.edu.hust.smarthome.service.ThingsboardService;
import vn.edu.hust.smarthome.service.UserService;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = PreAuthorizeRbacMatrixTest.TestConfig.class)
class PreAuthorizeRbacMatrixTest {

    private static final String BASE = "/smarthome/api/v1";

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class TestConfig implements WebMvcConfigurer {

        @Override
        public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
            JsonMapper snakeCaseMapper = JsonMapper.builder()
                    .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                    .build();
            converters.add(0, new JacksonJsonHttpMessageConverter(snakeCaseMapper));
        }

        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
            resolvers.add(new PageableHandlerMethodArgumentResolver());
        }

        @Bean
        AuthService authService() {
            return Mockito.mock(AuthService.class);
        }

        @Bean
        UserService userService() {
            return Mockito.mock(UserService.class);
        }

        @Bean
        HomeService homeService() {
            return Mockito.mock(HomeService.class);
        }

        @Bean
        RoomService roomService() {
            return Mockito.mock(RoomService.class);
        }

        @Bean
        DeviceService deviceService() {
            return Mockito.mock(DeviceService.class);
        }

        @Bean
        DeviceProvisioningService deviceProvisioningService() {
            return Mockito.mock(DeviceProvisioningService.class);
        }

        @Bean
        HomeRepository homeRepository() {
            return Mockito.mock(HomeRepository.class);
        }

        @Bean
        HomeMemberRepository homeMemberRepository() {
            return Mockito.mock(HomeMemberRepository.class);
        }

        @Bean
        DeviceRepository deviceRepository() {
            return Mockito.mock(DeviceRepository.class);
        }

        @Bean("homePerm")
        HomePermissionService homePerm(
                HomeRepository homeRepository,
                HomeMemberRepository homeMemberRepository,
                DeviceRepository deviceRepository
        ) {
            return new HomePermissionService(homeRepository, homeMemberRepository, deviceRepository);
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler();
        }

        @Bean
        AuthController authController(AuthService authService) {
            return new AuthController(authService);
        }

        @Bean
        UserController userController(UserService userService, HomeService homeService) {
            return new UserController(userService, homeService);
        }

        @Bean
        HomeController homeController(HomeService homeService) {
            return new HomeController(homeService);
        }

        @Bean
        RoomController roomController(RoomService roomService) {
            return new RoomController(roomService);
        }

        @Bean
        DeviceController deviceController(
                DeviceService deviceService,
                DeviceProvisioningService deviceProvisioningService
        ) {
            return new DeviceController(deviceService, deviceProvisioningService, Mockito.mock(TelemetryQueryService.class));
        }

        @Bean
        DeviceProvisioningController deviceProvisioningController(DeviceProvisioningService deviceProvisioningService) {
            return new DeviceProvisioningController(deviceProvisioningService);
        }

        @Bean
        PkiAdminController pkiAdminController(DeviceProvisioningService deviceProvisioningService) {
            return new PkiAdminController(deviceProvisioningService, Mockito.mock(ThingsboardService.class));
        }

        @Bean
        SecurityFilterChain testSecurityFilterChain(
                HttpSecurity http,
                HandlerExceptionResolver handlerExceptionResolver
        ) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(ex -> ex
                            .authenticationEntryPoint(new RestAuthenticationEntryPoint(handlerExceptionResolver))
                            .accessDeniedHandler(new RestAccessDeniedHandler(handlerExceptionResolver))
                    )
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(
                                    HttpMethod.POST,
                                    BASE + "/auth/register",
                                    BASE + "/auth/login",
                                    BASE + "/auth/refresh"
                            ).permitAll()
                            .anyRequest().authenticated()
                    )
                    .build();
        }
    }

    @Autowired
    private WebApplicationContext wac;
    @Autowired
    private AuthService authService;
    @Autowired
    private UserService userService;
    @Autowired
    private HomeService homeService;
    @Autowired
    private RoomService roomService;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private DeviceProvisioningService deviceProvisioningService;
    @Autowired
    private HomeRepository homeRepository;
    @Autowired
    private HomeMemberRepository homeMemberRepository;
    @Autowired
    private DeviceRepository deviceRepository;

    private MockMvc mockMvc;

    private UserPrincipal sysAdmin;
    private UserPrincipal homeAdmin;
    private UserPrincipal homeMember;
    private UserPrincipal outsider;

    @BeforeEach
    void setUp() {
        Mockito.reset(authService, userService, homeService, roomService, deviceService, deviceProvisioningService,
                homeRepository, homeMemberRepository, deviceRepository);

        mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();

        sysAdmin = principal(1L, "admin", SystemRole.ROLE_ADMIN);
        homeAdmin = principal(2L, "home_admin", SystemRole.ROLE_USER);
        homeMember = principal(3L, "home_member", SystemRole.ROLE_USER);
        outsider = principal(4L, "outsider", SystemRole.ROLE_USER);

        HomeEntity home1 = HomeEntity.builder().id(1L).name("Home 1").build();
        DeviceEntity nodeA = DeviceEntity.builder().id("node-a").home(home1).build();

        when(homeRepository.existsById(1L)).thenReturn(true);
        when(homeRepository.existsById(999L)).thenReturn(false);
        when(deviceRepository.findById("node-a")).thenReturn(Optional.of(nodeA));
        when(deviceRepository.findById("missing-node")).thenReturn(Optional.empty());

        when(homeMemberRepository.existsByHomeIdAndUserId(1L, 2L)).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserId(1L, 3L)).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserId(1L, 4L)).thenReturn(false);

        when(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(1L, 2L, Set.of(HomeRole.ADMIN))).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(1L, 3L, Set.of(HomeRole.ADMIN))).thenReturn(false);
        when(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(1L, 4L, Set.of(HomeRole.ADMIN))).thenReturn(false);

        when(authService.getCurrentUserProfile(any())).thenReturn(UserProfileResponse.builder().id(1L).build());
        when(userService.getMyProfile(any())).thenReturn(UserProfileResponse.builder().id(1L).build());
        when(userService.updateMyProfile(any(), any())).thenReturn(UserProfileResponse.builder().id(1L).build());
        when(userService.lookupActiveResident(any())).thenReturn(UserSummaryResponse.builder().id(3L).build());
        when(userService.listUsers(any(), any(), any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(userService.getUser(any(), any())).thenReturn(UserProfileResponse.builder().id(2L).build());
        when(userService.createUser(any(), any())).thenReturn(UserProfileResponse.builder().id(5L).build());
        when(userService.updateUser(any(), any(), any())).thenReturn(UserProfileResponse.builder().id(2L).build());

        when(homeService.listHomes(any(), any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(homeService.lookupHome(any(), any(), any())).thenReturn(HomeLookupResponse.builder().id(1L).build());
        when(homeService.createHome(any(), any())).thenReturn(HomeResponse.builder().id(1L).build());
        when(homeService.getHome(any(), any())).thenReturn(HomeResponse.builder().id(1L).build());
        when(homeService.updateHome(any(), any(), any())).thenReturn(HomeResponse.builder().id(1L).build());
        when(homeService.regenerateInviteCode(any(), any())).thenReturn(HomeResponse.builder().id(1L).build());
        when(homeService.listMembers(any(), any())).thenReturn(List.of());
        when(homeService.addMember(any(), any(), any())).thenReturn(HomeMemberResponse.builder().id(10L).build());
        when(homeService.updateMemberRole(any(), any(), any(), any())).thenReturn(HomeMemberResponse.builder().id(10L).build());
        when(homeService.createJoinRequest(any(), any(), any())).thenReturn(HomeJoinRequestResponse.builder().id(20L).build());
        when(homeService.createJoinRequestByCode(any(), any())).thenReturn(HomeJoinRequestResponse.builder().id(21L).build());
        when(homeService.listHomeJoinRequests(any(), any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(homeService.approveJoinRequest(any(), any(), any(), any())).thenReturn(HomeJoinRequestResponse.builder().id(20L).build());
        when(homeService.rejectJoinRequest(any(), any(), any(), any())).thenReturn(HomeJoinRequestResponse.builder().id(20L).build());
        when(homeService.listMyJoinRequests(any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(homeService.cancelMyJoinRequest(any(), any())).thenReturn(HomeJoinRequestResponse.builder().id(20L).build());

        when(roomService.listRooms(any(), any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(roomService.getRoom(any(), any(), any())).thenReturn(RoomResponse.builder().id(1L).homeId(1L).build());
        when(roomService.createRoom(any(), any(), any())).thenReturn(RoomResponse.builder().id(1L).homeId(1L).build());
        when(roomService.updateRoom(any(), any(), any(), any())).thenReturn(RoomResponse.builder().id(1L).homeId(1L).build());
        when(roomService.patchRoom(any(), any(), any(), any())).thenReturn(RoomResponse.builder().id(1L).homeId(1L).build());

        when(deviceService.listDevices(any(), any(), any(), any(), any(), any(), any())).thenReturn(PageResponse.empty(0, 20));
        when(deviceService.getDevice(any(), any())).thenReturn(DeviceResponse.builder().id("node-a").build());
        when(deviceService.updateDevice(any(), any(), any())).thenReturn(DeviceResponse.builder().id("node-a").build());
        when(deviceService.patchDevice(any(), any(), any())).thenReturn(DeviceResponse.builder().id("node-a").build());
        when(deviceProvisioningService.createChallenge(any(), any(), any()))
                .thenReturn(ProvisionChallengeResponse.builder().nonce("nonce-1").expiresInSeconds(180).build());
        when(deviceProvisioningService.registerDeviceX509(any(), any(), any()))
                .thenReturn(ProvisionedDeviceCredentialsResponse.builder().deviceId("node-c").build());
        when(deviceProvisioningService.rotateDeviceToken(any(), any()))
                .thenReturn(RotateDeviceTokenResponse.builder().deviceId("node-a").accessToken("tok").build());
        when(deviceProvisioningService.listRevocations(any())).thenReturn(PageResponse.empty(0, 20));
        when(deviceProvisioningService.revokeCertificate(any(), any()))
                .thenReturn(RevokedCertificateResponse.builder().certSerialNumber("AA").certLevel(RevokedCertLevel.DEVICE).build());
    }

    @Test
    void openAuthenticatedEndpoints_WorkForBothRolesWithoutPreAuthorize_AndRejectUnauthenticated() throws Exception {
        mockMvc.perform(get(BASE + "/users/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/homes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/devices")).andExpect(status().isUnauthorized());

        for (UserPrincipal p : List.of(sysAdmin, outsider)) {
            mockMvc.perform(get(BASE + "/auth/me").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/users/me").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(patch(BASE + "/users/me").with(user(p))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"full_name\":\"X\"}"))
                    .andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/users/lookup").with(user(p)).param("identifier", "member"))
                    .andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/homes").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/homes/lookup").with(user(p)).param("homeId", "1"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void userController_EnforcesSystemAdminAndSystemUserRules() throws Exception {
        String createUserJson = """
                {"username":"user1","email":"user1@smarthome.local","password":"Password@123","full_name":"User One"}
                """;

        // ROLE_ADMIN endpoints deny ROLE_USER with 403
        mockMvc.perform(get(BASE + "/users").with(user(homeAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/users/2").with(user(homeAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/users").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(createUserJson)).andExpect(status().isForbidden());
        mockMvc.perform(patch(BASE + "/users/2").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"full_name\":\"X\"}")).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/users/2").with(user(homeAdmin))).andExpect(status().isForbidden());

        // ROLE_ADMIN endpoints allow ROLE_ADMIN
        mockMvc.perform(get(BASE + "/users").with(user(sysAdmin))).andExpect(status().isOk());
        mockMvc.perform(get(BASE + "/users/2").with(user(sysAdmin))).andExpect(status().isOk());
        mockMvc.perform(post(BASE + "/users").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(createUserJson)).andExpect(status().isCreated());
        mockMvc.perform(patch(BASE + "/users/2").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"full_name\":\"X\"}")).andExpect(status().isOk());
        mockMvc.perform(delete(BASE + "/users/2").with(user(sysAdmin))).andExpect(status().isOk());

        // ROLE_USER-only join-request self endpoints deny ROLE_ADMIN
        mockMvc.perform(get(BASE + "/users/me/join-requests").with(user(sysAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/users/me/join-requests/20").with(user(sysAdmin))).andExpect(status().isForbidden());

        mockMvc.perform(get(BASE + "/users/me/join-requests").with(user(outsider))).andExpect(status().isOk());
        mockMvc.perform(delete(BASE + "/users/me/join-requests/20").with(user(outsider))).andExpect(status().isOk());
    }

    @Test
    void homeController_EnforcesSpelMatrixForSysAdminHomeAdminMemberOutsiderAnd404() throws Exception {
        String createHomeJson = """
                {"name":"H1","admin_user_id":2}
                """;

        // Create & Delete Home: only ROLE_ADMIN
        mockMvc.perform(post(BASE + "/homes").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(createHomeJson)).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(createHomeJson)).andExpect(status().isCreated());

        mockMvc.perform(delete(BASE + "/homes/1").with(user(homeAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/homes/1").with(user(sysAdmin))).andExpect(status().isOk());

        // Get Home & Members: ROLE_ADMIN, Home ADMIN, Home MEMBER -> 200; Outsider -> 403; Missing -> 404
        for (UserPrincipal p : List.of(sysAdmin, homeAdmin, homeMember)) {
            mockMvc.perform(get(BASE + "/homes/1").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/homes/1/members").with(user(p))).andExpect(status().isOk());
        }
        mockMvc.perform(get(BASE + "/homes/1").with(user(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/homes/1/members").with(user(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/homes/999").with(user(outsider)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        // Update Home: Home ADMIN can update name/address, CANNOT pass admin_user_id or tb_customer_id
        mockMvc.perform(patch(BASE + "/homes/1").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Renamed\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch(BASE + "/homes/1").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"admin_user_id\":3}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch(BASE + "/homes/1").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"tb_customer_id\":\"cust-1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch(BASE + "/homes/1").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"admin_user_id\":3,\"tb_customer_id\":\"cust-1\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch(BASE + "/homes/1").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Blocked\"}"))
                .andExpect(status().isForbidden());

        // Manage members / invite code / join-requests: ROLE_ADMIN & Home ADMIN -> 200/201; MEMBER -> 403
        for (UserPrincipal p : List.of(sysAdmin, homeAdmin)) {
            mockMvc.perform(post(BASE + "/homes/1/regenerate-invite-code").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(post(BASE + "/homes/1/members").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"user_id\":4}")).andExpect(status().isCreated());
            mockMvc.perform(patch(BASE + "/homes/1/members/3").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"home_role\":\"ADMIN\"}")).andExpect(status().isOk());
            mockMvc.perform(delete(BASE + "/homes/1/members/3").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/homes/1/join-requests").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(post(BASE + "/homes/1/join-requests/20/approve").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(post(BASE + "/homes/1/join-requests/20/reject").with(user(p))).andExpect(status().isOk());
        }
        mockMvc.perform(post(BASE + "/homes/1/regenerate-invite-code").with(user(homeMember))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/members").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content("{\"user_id\":4}")).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/homes/1/join-requests").with(user(homeMember))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/join-requests/20/approve").with(user(homeMember))).andExpect(status().isForbidden());

        // Leave home: ROLE_USER member -> 200; ROLE_ADMIN -> 403; Outsider -> 403
        mockMvc.perform(post(BASE + "/homes/1/leave").with(user(homeMember))).andExpect(status().isOk());
        mockMvc.perform(post(BASE + "/homes/1/leave").with(user(sysAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/leave").with(user(outsider))).andExpect(status().isForbidden());

        // Create join requests: ROLE_USER -> 201; ROLE_ADMIN -> 403
        mockMvc.perform(post(BASE + "/homes/1/join-requests").with(user(outsider))).andExpect(status().isCreated());
        mockMvc.perform(post(BASE + "/homes/1/join-requests").with(user(sysAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/join-requests/by-code").with(user(outsider))
                .contentType(MediaType.APPLICATION_JSON).content("{\"invite_code\":\"ABCD1234\"}")).andExpect(status().isCreated());
        mockMvc.perform(post(BASE + "/homes/join-requests/by-code").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"invite_code\":\"ABCD1234\"}")).andExpect(status().isForbidden());
    }

    @Test
    void deviceController_EnforcesSpelMatrixForSysAdminHomeAdminMemberOutsiderAnd404() throws Exception {
        String challengeJson = """
                {"serial_number": "node-c"}
                """;
        String registerX509Json = """
                {
                  "device_name": "Node C",
                  "nonce": "nonce-123",
                  "device_cert": "BASE64CERT",
                  "signature": "BASE64SIG"
                }
                """;
        String updateDeviceJson = """
                {
                  "name": "Node A Updated"
                }
                """;

        // GET /devices without homeId: accessible to ROLE_ADMIN and ROLE_USER
        mockMvc.perform(get(BASE + "/devices").with(user(outsider))).andExpect(status().isOk());
        mockMvc.perform(get(BASE + "/devices").with(user(sysAdmin))).andExpect(status().isOk());

        // GET /devices?homeId=1: member -> 200; outsider -> 403
        mockMvc.perform(get(BASE + "/devices").with(user(homeMember)).param("homeId", "1")).andExpect(status().isOk());
        mockMvc.perform(get(BASE + "/devices").with(user(outsider)).param("homeId", "1")).andExpect(status().isForbidden());

        // GET /devices/{id}: member -> 200; outsider -> 403; missing -> 404
        mockMvc.perform(get(BASE + "/devices/node-a").with(user(homeMember))).andExpect(status().isOk());
        mockMvc.perform(get(BASE + "/devices/node-a").with(user(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/devices/missing-node").with(user(outsider))).andExpect(status().isNotFound());

        // X.509 Provisioning, PUT/PATCH/Rotate/DELETE device: ROLE_ADMIN & Home ADMIN -> 200/201; Home MEMBER -> 403
        for (UserPrincipal p : List.of(sysAdmin, homeAdmin)) {
            mockMvc.perform(post(BASE + "/homes/1/devices/provision-challenge").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(challengeJson)).andExpect(status().isOk());
            mockMvc.perform(post(BASE + "/homes/1/devices/register-x509").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(registerX509Json)).andExpect(status().isCreated());
            mockMvc.perform(post(BASE + "/homes/1/devices/register-x509").with(user(p))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .param("device_name", "Node C")
                    .param("nonce", "nonce-123")
                    .param("device_cert", "BASE64CERT")
                    .param("signature", "BASE64SIG")).andExpect(status().isCreated());
            mockMvc.perform(multipart(BASE + "/homes/1/devices/register-x509")
                    .param("device_name", "Node C")
                    .param("nonce", "nonce-123")
                    .param("device_cert", "BASE64CERT")
                    .param("signature", "BASE64SIG")
                    .with(user(p))).andExpect(status().isCreated());
            mockMvc.perform(put(BASE + "/devices/node-a").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(updateDeviceJson)).andExpect(status().isOk());
            mockMvc.perform(patch(BASE + "/devices/node-a").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Patched\"}")).andExpect(status().isOk());
            mockMvc.perform(post(BASE + "/devices/node-a/rotate-token").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(delete(BASE + "/devices/node-a").with(user(p))).andExpect(status().isOk());
        }

        mockMvc.perform(post(BASE + "/homes/1/devices/provision-challenge").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content(challengeJson)).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content(registerX509Json)).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509").with(user(homeMember))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("device_name", "Node C")
                .param("nonce", "nonce-123")
                .param("device_cert", "BASE64CERT")
                .param("signature", "BASE64SIG")).andExpect(status().isForbidden());
        mockMvc.perform(multipart(BASE + "/homes/1/devices/register-x509")
                .param("device_name", "Node C")
                .param("nonce", "nonce-123")
                .param("device_cert", "BASE64CERT")
                .param("signature", "BASE64SIG")
                .with(user(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/homes/1/devices/provision-challenge").with(user(outsider))
                .contentType(MediaType.APPLICATION_JSON).content(challengeJson)).andExpect(status().isForbidden());
        mockMvc.perform(put(BASE + "/devices/node-a").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content(updateDeviceJson)).andExpect(status().isForbidden());
        mockMvc.perform(patch(BASE + "/devices/node-a").with(user(homeMember))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Patched\"}")).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/devices/node-a/rotate-token").with(user(homeMember))).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/devices/node-a").with(user(homeMember))).andExpect(status().isForbidden());

        // PKI Admin CRL endpoints: only ROLE_ADMIN
        String revokeJson = """
                {"cert_serial_number":"AABB","cert_level":"INTERMEDIATE_CA","reason":"Leak"}
                """;
        mockMvc.perform(get(BASE + "/pki/revocations").with(user(homeAdmin))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/pki/revocations").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(revokeJson)).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/pki/revocations/AABB").with(user(homeAdmin))).andExpect(status().isForbidden());

        mockMvc.perform(get(BASE + "/pki/revocations").with(user(sysAdmin))).andExpect(status().isOk());
        mockMvc.perform(post(BASE + "/pki/revocations").with(user(sysAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(revokeJson)).andExpect(status().isCreated());
        mockMvc.perform(delete(BASE + "/pki/revocations/AABB").with(user(sysAdmin))).andExpect(status().isOk());
    }

    @Test
    void roomController_EnforcesSpelMatrixForSysAdminHomeAdminMemberOutsiderAnd404() throws Exception {
        String createRoomJson = """
                {"name":"Phòng Ngủ","description":"Tầng 2"}
                """;
        String updateRoomJson = """
                {"name":"Phòng Ngủ Mới","description":"Tầng 2 sửa"}
                """;
        String patchRoomJson = """
                {"name":"Phòng Làm Việc","clear_description":true}
                """;

        // Unauthenticated -> 401
        mockMvc.perform(get(BASE + "/homes/1/rooms")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + "/homes/1/rooms")
                .contentType(MediaType.APPLICATION_JSON).content(createRoomJson)).andExpect(status().isUnauthorized());

        // Missing home 999 for non-ROLE_ADMIN -> 404 via HomePermissionService
        mockMvc.perform(get(BASE + "/homes/999/rooms").with(user(outsider)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
        mockMvc.perform(post(BASE + "/homes/999/rooms").with(user(homeAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(createRoomJson))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        // GET list & detail: ROLE_ADMIN, Home ADMIN, Home MEMBER -> 200; Outsider -> 403
        for (UserPrincipal p : List.of(sysAdmin, homeAdmin, homeMember)) {
            mockMvc.perform(get(BASE + "/homes/1/rooms").with(user(p))).andExpect(status().isOk());
            mockMvc.perform(get(BASE + "/homes/1/rooms/1").with(user(p))).andExpect(status().isOk());
        }
        mockMvc.perform(get(BASE + "/homes/1/rooms").with(user(outsider))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/homes/1/rooms/1").with(user(outsider))).andExpect(status().isForbidden());

        // POST / PUT / PATCH / DELETE: ROLE_ADMIN & Home ADMIN -> 201/200; Home MEMBER & Outsider -> 403
        for (UserPrincipal p : List.of(sysAdmin, homeAdmin)) {
            mockMvc.perform(post(BASE + "/homes/1/rooms").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(createRoomJson)).andExpect(status().isCreated());
            mockMvc.perform(put(BASE + "/homes/1/rooms/1").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(updateRoomJson)).andExpect(status().isOk());
            mockMvc.perform(patch(BASE + "/homes/1/rooms/1").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(patchRoomJson)).andExpect(status().isOk());
            mockMvc.perform(delete(BASE + "/homes/1/rooms/1").with(user(p))).andExpect(status().isOk());
        }

        for (UserPrincipal p : List.of(homeMember, outsider)) {
            mockMvc.perform(post(BASE + "/homes/1/rooms").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(createRoomJson)).andExpect(status().isForbidden());
            mockMvc.perform(put(BASE + "/homes/1/rooms/1").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(updateRoomJson)).andExpect(status().isForbidden());
            mockMvc.perform(patch(BASE + "/homes/1/rooms/1").with(user(p))
                    .contentType(MediaType.APPLICATION_JSON).content(patchRoomJson)).andExpect(status().isForbidden());
            mockMvc.perform(delete(BASE + "/homes/1/rooms/1").with(user(p))).andExpect(status().isForbidden());
        }
    }

    private static UserPrincipal principal(Long id, String username, SystemRole systemRole) {
        return new UserPrincipal(UserEntity.builder()
                .id(id)
                .username(username)
                .email(username + "@smarthome.local")
                .passwordHash("hash")
                .fullName(username)
                .systemRole(systemRole)
                .isActive(true)
                .build());
    }
}
