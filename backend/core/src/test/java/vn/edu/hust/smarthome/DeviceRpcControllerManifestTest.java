package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.controller.DeviceRpcController;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestDeleteResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestUpdateResponse;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.exception.GlobalExceptionHandler;
import vn.edu.hust.smarthome.service.DeviceRpcService;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeviceRpcControllerManifestTest {

    private DeviceRpcService deviceRpcService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        deviceRpcService = mock(DeviceRpcService.class);
        JsonMapper jsonMapper = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .build();
        mockMvc = MockMvcBuilders.standaloneSetup(new DeviceRpcController(deviceRpcService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(jsonMapper))
                .build();
    }

    @Test
    void putManifest_returnsSnakeCaseSuccessPayload() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "rpc_manifest",
                "manifest.json",
                MediaType.APPLICATION_JSON_VALUE,
                "{}".getBytes(StandardCharsets.UTF_8)
        );
        when(deviceRpcService.updateRpcManifest(any(), eq("pkg-1"), eq("beta"), eq("notes")))
                .thenReturn(RpcManifestUpdateResponse.builder()
                        .otaPackageId("pkg-1")
                        .deviceProfileId("prof-1")
                        .modelCode("ENV_NODE_V1")
                        .deviceType(DeviceType.ENVIRONMENT)
                        .firmwareTitle("smarthome-env-node")
                        .firmwareVersion("1.0.0")
                        .manifestHash("hash-abc")
                        .tag("beta")
                        .releaseNotes("notes")
                        .updatedAt(Instant.parse("2026-12-21T15:50:00Z"))
                        .build());

        mockMvc.perform(multipart(HttpMethod.PUT, "/smarthome/api/v1/devices/rpc/manifest")
                        .file(file)
                        .param("ota_package_id", "pkg-1")
                        .param("tag", "beta")
                        .param("release_notes", "notes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ota_package_id").value("pkg-1"))
                .andExpect(jsonPath("$.data.device_profile_id").value("prof-1"))
                .andExpect(jsonPath("$.data.model_code").value("ENV_NODE_V1"))
                .andExpect(jsonPath("$.data.firmware_title").value("smarthome-env-node"))
                .andExpect(jsonPath("$.data.firmware_version").value("1.0.0"))
                .andExpect(jsonPath("$.data.manifest_hash").value("hash-abc"))
                .andExpect(jsonPath("$.data.release_notes").value("notes"));
    }

    @Test
    void putManifest_missingFilePart_returnsCode400() throws Exception {
        mockMvc.perform(multipart(HttpMethod.PUT, "/smarthome/api/v1/devices/rpc/manifest")
                        .param("ota_package_id", "pkg-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void deleteManifest_returnsSnakeCaseSuccessPayload() throws Exception {
        when(deviceRpcService.deleteRpcManifest("pkg-1", null, null, null))
                .thenReturn(RpcManifestDeleteResponse.builder()
                        .otaPackageId("pkg-1")
                        .deviceProfileId("prof-1")
                        .modelCode("ENV_NODE_V1")
                        .firmwareTitle("smarthome-env-node")
                        .firmwareVersion("1.0.0")
                        .deletedKeys(List.of("rpc_schema", "manifest_hash", "manifest_updated_at"))
                        .deletedAt(Instant.parse("2026-12-21T15:55:00Z"))
                        .build());

        mockMvc.perform(delete("/smarthome/api/v1/devices/rpc/manifest")
                        .param("ota_package_id", "pkg-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ota_package_id").value("pkg-1"))
                .andExpect(jsonPath("$.data.model_code").value("ENV_NODE_V1"))
                .andExpect(jsonPath("$.data.deleted_keys[0]").value("rpc_schema"));
    }

    @Test
    void manifestEndpoints_requireAdminRole() throws Exception {
        Method putMethod = DeviceRpcController.class.getMethod(
                "updateRpcManifest",
                MultipartFile.class,
                String.class,
                String.class,
                String.class
        );
        PreAuthorize putAuth = putMethod.getAnnotation(PreAuthorize.class);
        assertNotNull(putAuth);
        assertEquals("hasRole('ADMIN')", putAuth.value());

        Method deleteMethod = DeviceRpcController.class.getMethod(
                "deleteRpcManifest",
                String.class,
                String.class,
                String.class,
                String.class
        );
        PreAuthorize deleteAuth = deleteMethod.getAnnotation(PreAuthorize.class);
        assertNotNull(deleteAuth);
        assertEquals("hasRole('ADMIN')", deleteAuth.value());
    }
}
