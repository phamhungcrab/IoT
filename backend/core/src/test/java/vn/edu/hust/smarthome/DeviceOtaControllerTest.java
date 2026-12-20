package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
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
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.controller.DeviceOtaController;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.GlobalExceptionHandler;
import vn.edu.hust.smarthome.security.RestAccessDeniedHandler;
import vn.edu.hust.smarthome.security.RestAuthenticationEntryPoint;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceOtaService;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.utils.RpcManifestValidator;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = DeviceOtaControllerTest.TestConfig.class)
class DeviceOtaControllerTest {

    private static final String OTA_URL = "/smarthome/api/v1/devices/ota";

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

        @Bean
        SmarthomeProperties smarthomeProperties() {
            SmarthomeProperties props = new SmarthomeProperties();
            props.getOta().setMaxFirmwareSizeBytes(1024L);
            props.getOta().setMaxManifestSizeBytes(65_536L);
            return props;
        }

        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        RpcManifestValidator rpcManifestValidator(JsonMapper jsonMapper, SmarthomeProperties properties) {
            return new RpcManifestValidator(jsonMapper, properties);
        }

        @Bean
        ThingsboardGateway thingsboardGateway() {
            return Mockito.mock(ThingsboardGateway.class);
        }

        @Bean
        DeviceOtaService deviceOtaService(
                RpcManifestValidator rpcManifestValidator,
                ThingsboardGateway thingsboardGateway,
                SmarthomeProperties properties
        ) {
            return new DeviceOtaService(rpcManifestValidator, thingsboardGateway, properties);
        }

        @Bean
        DeviceOtaController deviceOtaController(DeviceOtaService deviceOtaService) {
            return new DeviceOtaController(deviceOtaService);
        }

        @Bean
        GlobalExceptionHandler globalExceptionHandler() {
            return new GlobalExceptionHandler();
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
                            .requestMatchers(HttpMethod.POST, OTA_URL).authenticated()
                            .anyRequest().authenticated()
                    )
                    .build();
        }
    }

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private ThingsboardGateway thingsboardGateway;

    private MockMvc mockMvc;
    private UserPrincipal sysAdmin;
    private UserPrincipal regularUser;
    private byte[] validEnvManifest;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();
        reset(thingsboardGateway);
        sysAdmin = new UserPrincipal(UserEntity.builder()
                .id(1L).username("admin").email("admin@test.local").passwordHash("x")
                .fullName("Admin").systemRole(SystemRole.ROLE_ADMIN).isActive(true).build());
        regularUser = new UserPrincipal(UserEntity.builder()
                .id(2L).username("owner").email("owner@test.local").passwordHash("x")
                .fullName("Owner").systemRole(SystemRole.ROLE_USER).isActive(true).build());
        Path manifestPath = Files.exists(Path.of("../docs/schemas/examples/env-node-v1.rpc-manifest.json"))
                ? Path.of("../docs/schemas/examples/env-node-v1.rpc-manifest.json")
                : Path.of("../../docs/schemas/examples/env-node-v1.rpc-manifest.json");
        validEnvManifest = Files.readAllBytes(manifestPath);
    }

    @Test
    void uploadOta_Admin_Returns201WithSnakeCasePayload() throws Exception {
        byte[] fwBytes = "ESP32-BIN-TEST".getBytes(StandardCharsets.UTF_8);
        String expectedSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fwBytes));

        when(thingsboardGateway.uploadOtaPackage(any(ThingsboardGateway.TbOtaUploadCommand.class)))
                .thenAnswer(inv -> {
                    ThingsboardGateway.TbOtaUploadCommand cmd = inv.getArgument(0);
                    return new ThingsboardGateway.TbOtaUploadResult(
                            "ota-uuid-1",
                            "profile-uuid-1",
                            cmd.title(),
                            cmd.version(),
                            cmd.title() + " " + cmd.version(),
                            cmd.fileName(),
                            cmd.firmwareBytes().length,
                            "SHA256",
                            cmd.checksumSha256(),
                            Instant.parse("2026-12-21T00:10:00Z")
                    );
                });

        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "env-1.0.0.bin", "application/octet-stream", fwBytes))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest))
                        .param("tag", "stable")
                        .param("release_notes", "Initial OTA release")
                        .with(user(sysAdmin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.ota_package_id").value("ota-uuid-1"))
                .andExpect(jsonPath("$.data.device_profile_id").value("profile-uuid-1"))
                .andExpect(jsonPath("$.data.model_code").value("ENV_NODE_V1"))
                .andExpect(jsonPath("$.data.device_type").value("ENVIRONMENT"))
                .andExpect(jsonPath("$.data.title").value("smarthome-env-node"))
                .andExpect(jsonPath("$.data.version").value("1.0.0"))
                .andExpect(jsonPath("$.data.file_name").value("env-1.0.0.bin"))
                .andExpect(jsonPath("$.data.checksum_algorithm").value("SHA256"))
                .andExpect(jsonPath("$.data.checksum_sha256").value(expectedSha))
                .andExpect(jsonPath("$.data.manifest_hash").isString());

        verify(thingsboardGateway).uploadOtaPackage(any(ThingsboardGateway.TbOtaUploadCommand.class));
    }

    @Test
    void uploadOta_EnforcesRbac_403ForUser_401ForAnonymous() throws Exception {
        byte[] fwBytes = "ESP32-BIN".getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", fwBytes))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest))
                        .with(user(regularUser)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", fwBytes))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(thingsboardGateway);
    }

    @Test
    void uploadOta_ValidationAndConflictErrors() throws Exception {
        // Empty firmware
        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", new byte[0]))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest))
                        .with(user(sysAdmin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Oversized firmware (> 1024 bytes in test config)
        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", new byte[2048]))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest))
                        .with(user(sysAdmin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Invalid manifest JSON
        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", "abc".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", "{invalid".getBytes(StandardCharsets.UTF_8)))
                        .with(user(sysAdmin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Duplicate package -> 409 Conflict
        when(thingsboardGateway.uploadOtaPackage(any(ThingsboardGateway.TbOtaUploadCommand.class)))
                .thenThrow(new DuplicateResourceException("ota.error.package_already_exists", "smarthome-env-node", "1.0.0"));

        mockMvc.perform(multipart(OTA_URL)
                        .file(new MockMultipartFile("firmware_file", "fw.bin", "application/octet-stream", "abc".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("rpc_manifest", "rpc-manifest.json", "application/json", validEnvManifest))
                        .with(user(sysAdmin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }
}
