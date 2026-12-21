package vn.edu.hust.smarthome;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestClient;
import org.thingsboard.client.ApiException;
import org.thingsboard.client.api.ThingsboardApi;
import org.thingsboard.client.model.AttributeData;
import org.thingsboard.client.model.DeviceProfileId;
import org.thingsboard.client.model.DeviceProfileInfo;
import org.thingsboard.client.model.OtaPackageId;
import org.thingsboard.client.model.OtaPackageInfo;
import org.thingsboard.client.model.OtaPackageType;
import org.thingsboard.client.model.PageDataDeviceProfileInfo;
import org.thingsboard.client.model.PageDataOtaPackageInfo;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestDeleteCommand;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestDeleteResult;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestUpdateCommand;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbManifestUpdateResult;
import vn.edu.hust.smarthome.service.ThingsboardService;

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThingsboardServiceManifestTest {

    private static final UUID PROFILE_ID = UUID.fromString("2c8a4b10-1234-11f1-8abc-0242ac120001");
    private static final UUID OTHER_PROFILE_ID = UUID.fromString("3c8a4b10-1234-11f1-8abc-0242ac120009");
    private static final UUID PKG_ID = UUID.fromString("7f3c1e20-1234-11f1-8abc-0242ac120002");

    private ThingsboardApi tbClient;
    private JsonMapper jsonMapper;
    private ExecutorService executor;
    private ThingsboardService thingsboardService;

    @BeforeEach
    void setUp() throws Exception {
        tbClient = mock(ThingsboardApi.class);
        RestClient tbRestClient = mock(RestClient.class);
        SmarthomeProperties properties = new SmarthomeProperties();
        properties.getThingsboard().setCallTimeoutMs(5000);
        jsonMapper = JsonMapper.builder().build();
        executor = Executors.newVirtualThreadPerTaskExecutor();

        Constructor<ThingsboardService> ctor = ThingsboardService.class.getDeclaredConstructor(
                ThingsboardApi.class,
                RestClient.class,
                SmarthomeProperties.class,
                JsonMapper.class,
                ExecutorService.class
        );
        ctor.setAccessible(true);
        thingsboardService = ctor.newInstance(tbClient, tbRestClient, properties, jsonMapper, executor);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void updateOtaPackageManifest_paginatesAndRequiresExactTitleAndVersion() throws Exception {
        stubProfile("ENV_NODE_V1", PROFILE_ID);

        OtaPackageInfo wrongTitle = otaPackage(UUID.randomUUID(), PROFILE_ID, OtaPackageType.FIRMWARE, "other-title", "1.0.0");
        OtaPackageInfo exactMatch = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "1.0.0");

        when(tbClient.getOtaPackagesByDeviceProfileAndType(any(ThingsboardApi.GetOtaPackagesByDeviceProfileAndTypeArgs.class)))
                .thenReturn(new PageDataOtaPackageInfo(2, 2L, true).data(List.of(wrongTitle)))
                .thenReturn(new PageDataOtaPackageInfo(2, 2L, false).data(List.of(exactMatch)));

        TbManifestUpdateResult result = thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(
                        null,
                        "ENV_NODE_V1",
                        "ENV_NODE_V1",
                        "smarthome-env-node",
                        "1.0.0",
                        "patched",
                        null,
                        Map.of("schema_version", "1.0"),
                        "abc123"
                )
        );

        assertEquals(PKG_ID.toString(), result.otaPackageId());
        assertEquals(PROFILE_ID.toString(), result.deviceProfileId());
        assertNotNull(result.updatedAt());

        ArgumentCaptor<ThingsboardApi.SaveEntityAttributesV1Args> captor =
                ArgumentCaptor.forClass(ThingsboardApi.SaveEntityAttributesV1Args.class);
        verify(tbClient).saveEntityAttributesV1(captor.capture());

        ThingsboardApi.SaveEntityAttributesV1Args saved = captor.getValue();
        assertEquals("OTA_PACKAGE", saved.entityType());
        assertEquals(PKG_ID.toString(), saved.entityId());
        assertEquals("SERVER_SCOPE", saved.scope());

        Map<String, Object> body = jsonMapper.readValue(saved.body(), new TypeReference<>() {});
        assertEquals("abc123", body.get("manifest_hash"));
        assertEquals("ENV_NODE_V1", body.get("model_code"));
        assertEquals("1.0.0", body.get("firmware_version"));
        assertEquals("patched", body.get("release_tag"));
        assertTrue(body.containsKey("manifest_updated_at"));
        assertFalse(body.containsKey("uploaded_at"));
        assertFalse(body.containsKey("release_notes"));
        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));
    }

    @Test
    void updateOtaPackageManifest_throwsNotFoundWithoutDeletingWhenMissing() throws Exception {
        stubProfile("ENV_NODE_V1", PROFILE_ID);
        OtaPackageInfo onlyVersionMatch = otaPackage(UUID.randomUUID(), PROFILE_ID, OtaPackageType.FIRMWARE, "different", "1.0.0");
        when(tbClient.getOtaPackagesByDeviceProfileAndType(any(ThingsboardApi.GetOtaPackagesByDeviceProfileAndTypeArgs.class)))
                .thenReturn(new PageDataOtaPackageInfo(1, 1L, false).data(List.of(onlyVersionMatch)));

        assertThrows(ResourceNotFoundException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(null, "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));
        verify(tbClient, never()).saveEntityAttributesV1(any(ThingsboardApi.SaveEntityAttributesV1Args.class));
        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));
    }

    @Test
    void updateOtaPackageManifest_validatesUuidNotFoundTypeAndIdentityMismatch() throws Exception {
        stubProfile("ENV_NODE_V1", PROFILE_ID);

        assertThrows(BadRequestException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand("not-a-uuid", "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));

        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenThrow(new ApiException(404, "Not Found"));
        assertThrows(ResourceNotFoundException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(PKG_ID.toString(), "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));

        OtaPackageInfo softwarePkg = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.SOFTWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(softwarePkg);
        assertThrows(BadRequestException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(PKG_ID.toString(), "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));

        OtaPackageInfo wrongProfile = otaPackage(PKG_ID, OTHER_PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(wrongProfile);
        assertThrows(BadRequestException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(PKG_ID.toString(), "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));

        OtaPackageInfo wrongVersion = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "9.9.9");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(wrongVersion);
        assertThrows(BadRequestException.class, () -> thingsboardService.updateOtaPackageManifest(
                new TbManifestUpdateCommand(PKG_ID.toString(), "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0", null, null, Map.of(), "h")
        ));
    }

    @Test
    void deleteOtaPackageManifest_byId_deletesOnlyManifestKeysAndResolvesModelCodeFallback() throws Exception {
        OtaPackageInfo pkg = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(pkg);

        AttributeData schemaAttr = new AttributeData(1L, "rpc_schema")
                .value(Map.of("identity", Map.of("model_code", "ENV_NODE_V1")));
        when(tbClient.getAttributesByScope(any(ThingsboardApi.GetAttributesByScopeArgs.class)))
                .thenReturn(List.of(schemaAttr));

        TbManifestDeleteResult result = thingsboardService.deleteOtaPackageManifest(
                new TbManifestDeleteCommand(PKG_ID.toString(), null, null, null, null)
        );

        assertEquals(PKG_ID.toString(), result.otaPackageId());
        assertEquals("ENV_NODE_V1", result.modelCode());
        assertEquals(List.of("rpc_schema", "manifest_hash", "manifest_updated_at"), result.deletedKeys());

        ArgumentCaptor<ThingsboardApi.DeleteEntityAttributesArgs> captor =
                ArgumentCaptor.forClass(ThingsboardApi.DeleteEntityAttributesArgs.class);
        verify(tbClient).deleteEntityAttributes(captor.capture());
        assertEquals("OTA_PACKAGE", captor.getValue().entityType());
        assertEquals(PKG_ID.toString(), captor.getValue().entityId());
        assertEquals("SERVER_SCOPE", captor.getValue().scope());
        assertEquals("rpc_schema,manifest_hash,manifest_updated_at", captor.getValue().keys());
        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));
    }

    @Test
    void deleteOtaPackageManifest_whenSchemaMissing_throwsNotFoundWithoutDeletingAttrs() throws Exception {
        stubProfile("ENV_NODE_V1", PROFILE_ID);
        OtaPackageInfo pkg = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackagesByDeviceProfileAndType(any(ThingsboardApi.GetOtaPackagesByDeviceProfileAndTypeArgs.class)))
                .thenReturn(new PageDataOtaPackageInfo(1, 1L, false).data(List.of(pkg)));
        when(tbClient.getAttributesByScope(any(ThingsboardApi.GetAttributesByScopeArgs.class)))
                .thenReturn(List.of(new AttributeData(1L, "model_code").value("ENV_NODE_V1")));

        assertThrows(ResourceNotFoundException.class, () -> thingsboardService.deleteOtaPackageManifest(
                new TbManifestDeleteCommand(null, "ENV_NODE_V1", "ENV_NODE_V1", "smarthome-env-node", "1.0.0")
        ));
        verify(tbClient, never()).deleteEntityAttributes(any(ThingsboardApi.DeleteEntityAttributesArgs.class));
        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));
    }

    @Test
    void deleteOtaPackageManifest_rejectsInvalidUuidSoftwareTypeAndIdentityMismatch() throws Exception {
        stubProfile("ENV_NODE_V1", PROFILE_ID);
        assertThrows(BadRequestException.class, () -> thingsboardService.deleteOtaPackageManifest(
                new TbManifestDeleteCommand("bad-uuid", null, null, null, null)
        ));

        OtaPackageInfo softwarePkg = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.SOFTWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(softwarePkg);
        assertThrows(BadRequestException.class, () -> thingsboardService.deleteOtaPackageManifest(
                new TbManifestDeleteCommand(PKG_ID.toString(), null, null, null, null)
        ));

        OtaPackageInfo fwPkg = otaPackage(PKG_ID, PROFILE_ID, OtaPackageType.FIRMWARE, "smarthome-env-node", "1.0.0");
        when(tbClient.getOtaPackageInfoById(any(ThingsboardApi.GetOtaPackageInfoByIdArgs.class)))
                .thenReturn(fwPkg);
        assertThrows(BadRequestException.class, () -> thingsboardService.deleteOtaPackageManifest(
                new TbManifestDeleteCommand(PKG_ID.toString(), "ENV_NODE_V1", "ENV_NODE_V1", "wrong-title", "1.0.0")
        ));
        verify(tbClient, never()).deleteEntityAttributes(any(ThingsboardApi.DeleteEntityAttributesArgs.class));
    }

    private void stubProfile(String name, UUID profileId) throws Exception {
        DeviceProfileInfo profile = new DeviceProfileInfo()
                .id(new DeviceProfileId().id(profileId))
                .name(name);
        when(tbClient.getDeviceProfileInfos(any(ThingsboardApi.GetDeviceProfileInfosArgs.class)))
                .thenReturn(new PageDataDeviceProfileInfo().data(List.of(profile)));
    }

    private OtaPackageInfo otaPackage(
            UUID id,
            UUID profileId,
            OtaPackageType type,
            String title,
            String version
    ) {
        return new OtaPackageInfo()
                .id(new OtaPackageId().id(id))
                .deviceProfileId(new DeviceProfileId().id(profileId))
                .type(type)
                .title(title)
                .version(version);
    }
}
