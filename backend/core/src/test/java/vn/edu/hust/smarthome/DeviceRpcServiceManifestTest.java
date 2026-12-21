package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.IdentitySpec;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestDeleteResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestUpdateResponse;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.repository.ControlLogRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.service.DeviceRpcService;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestDeleteCommand;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestDeleteResult;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestUpdateCommand;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestUpdateResult;
import vn.edu.hust.smarthome.utils.RedisCacheResolver;
import vn.edu.hust.smarthome.utils.RpcCommandValidator;
import vn.edu.hust.smarthome.utils.RpcManifestValidator;
import vn.edu.hust.smarthome.utils.RpcManifestValidator.ValidatedManifest;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DeviceRpcServiceManifestTest {

    private DeviceRepository deviceRepository;
    private ThingsboardGateway thingsboardGateway;
    private RpcManifestValidator rpcManifestValidator;
    private RedisCacheResolver redisCacheResolver;
    private SmarthomeProperties properties;
    private DeviceRpcService deviceRpcService;

    @BeforeEach
    void setUp() {
        deviceRepository = mock(DeviceRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        ControlLogRepository controlLogRepository = mock(ControlLogRepository.class);
        HomePermissionService homePermissionService = mock(HomePermissionService.class);
        thingsboardGateway = mock(ThingsboardGateway.class);
        RpcCommandValidator rpcCommandValidator = mock(RpcCommandValidator.class);
        rpcManifestValidator = mock(RpcManifestValidator.class);
        redisCacheResolver = mock(RedisCacheResolver.class);
        properties = new SmarthomeProperties();

        deviceRpcService = new DeviceRpcService(
                deviceRepository,
                userRepository,
                controlLogRepository,
                homePermissionService,
                thingsboardGateway,
                rpcCommandValidator,
                rpcManifestValidator,
                redisCacheResolver,
                properties
        );
    }

    @Test
    void updateRpcManifest_withoutPackageId_validatesUpdatesAndEvictsRedisCache() {
        byte[] jsonBytes = "{}".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("rpc_manifest", "manifest.json", "application/json", jsonBytes);

        ValidatedManifest validated = sampleValidatedManifest("ENV_NODE_V1", "ENVIRONMENT", "smarthome-env-node", "1.0.0", "hash-123");
        when(rpcManifestValidator.validateAndHash(jsonBytes)).thenReturn(validated);

        Instant now = Instant.parse("2026-12-21T15:00:00Z");
        when(thingsboardGateway.updateOtaPackageManifest(any())).thenReturn(
                new TbManifestUpdateResult("pkg-1", "prof-1", "smarthome-env-node", "1.0.0", "old-tag", now)
        );
        when(deviceRepository.findIdsByModelCode("ENV_NODE_V1")).thenReturn(List.of("dev-1", "dev-2"));

        RpcManifestUpdateResponse response = deviceRpcService.updateRpcManifest(file, null, "  ", null);

        ArgumentCaptor<TbManifestUpdateCommand> captor = ArgumentCaptor.forClass(TbManifestUpdateCommand.class);
        verify(thingsboardGateway).updateOtaPackageManifest(captor.capture());
        TbManifestUpdateCommand cmd = captor.getValue();
        assertNull(cmd.otaPackageId());
        assertEquals("ENV_NODE_V1", cmd.tbProfileType());
        assertEquals("ENV_NODE_V1", cmd.modelCode());
        assertEquals("smarthome-env-node", cmd.title());
        assertEquals("1.0.0", cmd.version());
        assertNull(cmd.tag());
        assertNull(cmd.releaseNotes());
        assertEquals("hash-123", cmd.manifestHash());

        verify(redisCacheResolver).deleteCaches(List.of("rpc:schema:dev-1", "rpc:schema:dev-2"));

        assertEquals("pkg-1", response.otaPackageId());
        assertEquals("prof-1", response.deviceProfileId());
        assertEquals("ENV_NODE_V1", response.modelCode());
        assertEquals(DeviceType.ENVIRONMENT, response.deviceType());
        assertEquals("smarthome-env-node", response.firmwareTitle());
        assertEquals("1.0.0", response.firmwareVersion());
        assertEquals("hash-123", response.manifestHash());
        assertEquals("old-tag", response.tag());
        assertNull(response.releaseNotes());
        assertEquals(now, response.updatedAt());
    }

    @Test
    void updateRpcManifest_withPackageIdAndMetadata_forwardsNormalizedParams() {
        byte[] jsonBytes = "{}".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("rpc_manifest", "manifest.json", "application/json", jsonBytes);

        ValidatedManifest validated = sampleValidatedManifest("ENV_NODE_V1", "ENVIRONMENT", "smarthome-env-node", "1.2.0", "hash-456");
        when(rpcManifestValidator.validateAndHash(jsonBytes)).thenReturn(validated);
        when(thingsboardGateway.updateOtaPackageManifest(any())).thenReturn(
                new TbManifestUpdateResult("pkg-2", "prof-1", "smarthome-env-node", "1.2.0", "stable", Instant.now())
        );
        when(deviceRepository.findIdsByModelCode("ENV_NODE_V1")).thenReturn(List.of());

        RpcManifestUpdateResponse response = deviceRpcService.updateRpcManifest(
                file,
                "  11111111-1111-1111-1111-111111111111  ",
                "  beta  ",
                "  Updated SDUI labels  "
        );

        ArgumentCaptor<TbManifestUpdateCommand> captor = ArgumentCaptor.forClass(TbManifestUpdateCommand.class);
        verify(thingsboardGateway).updateOtaPackageManifest(captor.capture());
        assertEquals("11111111-1111-1111-1111-111111111111", captor.getValue().otaPackageId());
        assertEquals("beta", captor.getValue().tag());
        assertEquals("Updated SDUI labels", captor.getValue().releaseNotes());
        assertEquals("beta", response.tag());
        assertEquals("Updated SDUI labels", response.releaseNotes());
        verify(redisCacheResolver, never()).deleteCaches(any());
    }

    @Test
    void updateRpcManifest_rejectsEmptyOrOversizedOrInvalidManifest() {
        MockMultipartFile emptyFile = new MockMultipartFile("rpc_manifest", "empty.json", "application/json", new byte[0]);
        assertThrows(BadRequestException.class, () -> deviceRpcService.updateRpcManifest(emptyFile, null, null, null));

        properties.getOta().setMaxManifestSizeBytes(10L);
        MockMultipartFile bigFile = new MockMultipartFile("rpc_manifest", "big.json", "application/json", "01234567890".getBytes(StandardCharsets.UTF_8));
        assertThrows(BadRequestException.class, () -> deviceRpcService.updateRpcManifest(bigFile, null, null, null));

        properties.getOta().setMaxManifestSizeBytes(262_144L);
        byte[] badBytes = "invalid".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile badFile = new MockMultipartFile("rpc_manifest", "bad.json", "application/json", badBytes);
        when(rpcManifestValidator.validateAndHash(badBytes)).thenThrow(new BadRequestException("ota.error.manifest_invalid_json"));
        assertThrows(BadRequestException.class, () -> deviceRpcService.updateRpcManifest(badFile, null, null, null));

        verifyNoInteractions(thingsboardGateway, redisCacheResolver);
    }

    @Test
    void deleteRpcManifest_byPackageId_evictsRedisUsingResolvedModelCode() {
        Instant deletedAt = Instant.parse("2026-12-21T15:55:00Z");
        when(thingsboardGateway.deleteOtaPackageManifest(any())).thenReturn(
                new TbManifestDeleteResult(
                        "11111111-1111-1111-1111-111111111111",
                        "prof-1",
                        "ENV_NODE_V1",
                        "smarthome-env-node",
                        "1.0.0",
                        List.of("rpc_schema", "manifest_hash", "manifest_updated_at"),
                        deletedAt
                )
        );
        when(deviceRepository.findIdsByModelCode("ENV_NODE_V1")).thenReturn(List.of("dev-9"));

        RpcManifestDeleteResponse response = deviceRpcService.deleteRpcManifest(
                " 11111111-1111-1111-1111-111111111111 ",
                null,
                null,
                null
        );

        ArgumentCaptor<TbManifestDeleteCommand> captor = ArgumentCaptor.forClass(TbManifestDeleteCommand.class);
        verify(thingsboardGateway).deleteOtaPackageManifest(captor.capture());
        assertEquals("11111111-1111-1111-1111-111111111111", captor.getValue().otaPackageId());
        assertNull(captor.getValue().tbProfileType());

        verify(redisCacheResolver).deleteCaches(List.of("rpc:schema:dev-9"));
        assertEquals("ENV_NODE_V1", response.modelCode());
        assertEquals(List.of("rpc_schema", "manifest_hash", "manifest_updated_at"), response.deletedKeys());
        assertEquals(deletedAt, response.deletedAt());
    }

    @Test
    void deleteRpcManifest_byIdentity_resolvesProfileAndEvictsCache() {
        when(thingsboardGateway.deleteOtaPackageManifest(any())).thenReturn(
                new TbManifestDeleteResult(
                        "pkg-3",
                        "prof-sec",
                        "SEC_NODE_V1",
                        "smarthome-sec-node",
                        "2.0.0",
                        List.of("rpc_schema", "manifest_hash", "manifest_updated_at"),
                        Instant.now()
                )
        );
        when(deviceRepository.findIdsByModelCode("SEC_NODE_V1")).thenReturn(List.of("sec-1"));

        deviceRpcService.deleteRpcManifest(null, " SEC_NODE_V1 ", " smarthome-sec-node ", " 2.0.0 ");

        ArgumentCaptor<TbManifestDeleteCommand> captor = ArgumentCaptor.forClass(TbManifestDeleteCommand.class);
        verify(thingsboardGateway).deleteOtaPackageManifest(captor.capture());
        assertNull(captor.getValue().otaPackageId());
        assertEquals("SEC_NODE_V1", captor.getValue().tbProfileType());
        assertEquals("SEC_NODE_V1", captor.getValue().modelCode());
        assertEquals("smarthome-sec-node", captor.getValue().title());
        assertEquals("2.0.0", captor.getValue().version());
        verify(redisCacheResolver).deleteCaches(List.of("rpc:schema:sec-1"));
    }

    @Test
    void deleteRpcManifest_rejectsMissingLocatorAndUnsupportedModelCode() {
        assertThrows(BadRequestException.class, () -> deviceRpcService.deleteRpcManifest(null, "ENV_NODE_V1", "title", null));
        assertThrows(BadRequestException.class, () -> deviceRpcService.deleteRpcManifest(null, "UNKNOWN_MODEL", "title", "1.0.0"));
        verifyNoInteractions(thingsboardGateway, redisCacheResolver);
    }

    private ValidatedManifest sampleValidatedManifest(
            String modelCode,
            String deviceType,
            String title,
            String version,
            String hash
    ) {
        IdentitySpec identity = new IdentitySpec(modelCode, deviceType, title, version, null);
        RpcManifest manifest = new RpcManifest(null, "1.0", identity, null, null, List.of(), null);
        return new ValidatedManifest(manifest, Map.of("schema_version", "1.0"), hash);
    }
}
