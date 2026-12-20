package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thingsboard.client.ApiException;
import org.thingsboard.client.ThingsboardClient;
import org.thingsboard.client.api.ThingsboardApi;
import org.thingsboard.client.model.DeviceProfileId;
import org.thingsboard.client.model.DeviceProfileInfo;
import org.thingsboard.client.model.OtaPackageId;
import org.thingsboard.client.model.OtaPackageInfo;
import org.thingsboard.client.model.OtaPackageType;
import org.thingsboard.client.model.PageDataDeviceProfileInfo;
import org.thingsboard.client.model.SaveOtaPackageInfoRequest;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.service.ThingsboardService;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThingsboardServiceOtaUnitTest {

    @Mock
    private ThingsboardClient tbClient;

    private ThingsboardService thingsboardService;
    private UUID profileUuid;
    private UUID otaUuid;

    @BeforeEach
    void setUp() {
        thingsboardService = new ThingsboardService(
                tbClient,
                new SmarthomeProperties(),
                JsonMapper.builder().build()
        );
        profileUuid = UUID.randomUUID();
        otaUuid = UUID.randomUUID();
    }

    @Test
    void uploadOtaPackage_HappyPath_ExecutesThreeStepsAndCleansTempFile() throws Exception {
        mockProfileLookup("ENV_NODE_V1", profileUuid);
        mockCreatedOtaPackage(otaUuid, "smarthome-env-node", "1.0.0");

        OtaPackageInfo uploadedInfo = new OtaPackageInfo()
                .id(new OtaPackageId().id(otaUuid))
                .title("smarthome-env-node")
                .version("1.0.0")
                .type(OtaPackageType.FIRMWARE);
        ArgumentCaptor<ThingsboardApi.SaveOtaPackageDataArgs> dataCaptor =
                ArgumentCaptor.forClass(ThingsboardApi.SaveOtaPackageDataArgs.class);
        when(tbClient.saveOtaPackageData(dataCaptor.capture())).thenReturn(uploadedInfo);
        when(tbClient.saveEntityAttributesV1(any(ThingsboardApi.SaveEntityAttributesV1Args.class))).thenReturn("");

        var cmd = sampleCommand();
        ThingsboardGateway.TbOtaUploadResult result = thingsboardService.uploadOtaPackage(cmd);

        assertEquals(otaUuid.toString(), result.otaPackageId());
        assertEquals(profileUuid.toString(), result.deviceProfileId());
        assertEquals("SHA256", result.checksumAlgorithm());
        assertEquals(cmd.checksumSha256(), result.checksumSha256());
        assertEquals(cmd.firmwareBytes().length, result.dataSize());

        InOrder order = inOrder(tbClient);
        order.verify(tbClient).getDeviceProfileInfos(any(ThingsboardApi.GetDeviceProfileInfosArgs.class));
        order.verify(tbClient).saveOtaPackageInfo(any(ThingsboardApi.SaveOtaPackageInfoArgs.class));
        order.verify(tbClient).saveOtaPackageData(any(ThingsboardApi.SaveOtaPackageDataArgs.class));
        ArgumentCaptor<ThingsboardApi.SaveEntityAttributesV1Args> attrCaptor =
                ArgumentCaptor.forClass(ThingsboardApi.SaveEntityAttributesV1Args.class);
        order.verify(tbClient).saveEntityAttributesV1(attrCaptor.capture());

        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));

        ThingsboardApi.SaveOtaPackageDataArgs dataArgs = dataCaptor.getValue();
        assertEquals(otaUuid.toString(), dataArgs.otaPackageId());
        assertEquals("SHA256", dataArgs.checksumAlgorithm());
        assertEquals(cmd.checksumSha256(), dataArgs.checksum());
        assertEquals("firmware.bin", dataArgs._file().getName());
        assertFalse(Files.exists(dataArgs._file().toPath()), "Temp file must be deleted after upload");

        ThingsboardApi.SaveEntityAttributesV1Args attrArgs = attrCaptor.getValue();
        assertEquals("OTA_PACKAGE", attrArgs.entityType());
        assertEquals(otaUuid.toString(), attrArgs.entityId());
        assertEquals("SERVER_SCOPE", attrArgs.scope());
        assertTrue(attrArgs.body().contains("\"rpc_schema\""));
        assertTrue(attrArgs.body().contains("\"manifest_hash\":\"" + cmd.manifestHash() + "\""));
        assertTrue(attrArgs.body().contains("\"model_code\":\"ENV_NODE_V1\""));
        assertTrue(attrArgs.body().contains("\"firmware_version\":\"1.0.0\""));
    }

    @Test
    void uploadOtaPackage_RollsBackWhenBinaryUploadFails() throws Exception {
        mockProfileLookup("ENV_NODE_V1", profileUuid);
        mockCreatedOtaPackage(otaUuid, "smarthome-env-node", "1.0.0");
        when(tbClient.saveOtaPackageData(any(ThingsboardApi.SaveOtaPackageDataArgs.class)))
                .thenThrow(new ApiException(500, "upload error"));

        assertThrows(IllegalStateException.class, () -> thingsboardService.uploadOtaPackage(sampleCommand()));
        ArgumentCaptor<ThingsboardApi.DeleteOtaPackageArgs> deleteCaptor =
                ArgumentCaptor.forClass(ThingsboardApi.DeleteOtaPackageArgs.class);
        verify(tbClient).deleteOtaPackage(deleteCaptor.capture());
        assertEquals(otaUuid.toString(), deleteCaptor.getValue().otaPackageId());
        verify(tbClient, never()).saveEntityAttributesV1(any(ThingsboardApi.SaveEntityAttributesV1Args.class));
    }

    @Test
    void uploadOtaPackage_RollsBackWhenServerScopeAttributeSaveFails() throws Exception {
        mockProfileLookup("ENV_NODE_V1", profileUuid);
        mockCreatedOtaPackage(otaUuid, "smarthome-env-node", "1.0.0");
        when(tbClient.saveOtaPackageData(any(ThingsboardApi.SaveOtaPackageDataArgs.class)))
                .thenReturn(new OtaPackageInfo().id(new OtaPackageId().id(otaUuid)));
        when(tbClient.saveEntityAttributesV1(any(ThingsboardApi.SaveEntityAttributesV1Args.class)))
                .thenThrow(new ApiException(400, "attribute save failed"));

        assertThrows(IllegalStateException.class, () -> thingsboardService.uploadOtaPackage(sampleCommand()));
        ArgumentCaptor<ThingsboardApi.DeleteOtaPackageArgs> deleteCaptor =
                ArgumentCaptor.forClass(ThingsboardApi.DeleteOtaPackageArgs.class);
        verify(tbClient).deleteOtaPackage(deleteCaptor.capture());
        assertEquals(otaUuid.toString(), deleteCaptor.getValue().otaPackageId());
    }

    @Test
    void uploadOtaPackage_DuplicatePackageMapsToConflictException() throws Exception {
        mockProfileLookup("ENV_NODE_V1", profileUuid);
        when(tbClient.saveOtaPackageInfo(any(ThingsboardApi.SaveOtaPackageInfoArgs.class)))
                .thenThrow(new ApiException(400, "bad request", null, "{\"message\":\"OtaPackage with such title and version already exists!\"}"));

        DuplicateResourceException ex = assertThrows(
                DuplicateResourceException.class,
                () -> thingsboardService.uploadOtaPackage(sampleCommand())
        );
        assertEquals("ota.error.package_already_exists", ex.getMessage());
        verify(tbClient, never()).deleteOtaPackage(any(ThingsboardApi.DeleteOtaPackageArgs.class));
    }

    private void mockProfileLookup(String profileName, UUID id) throws Exception {
        DeviceProfileInfo profile = new DeviceProfileInfo()
                .id(new DeviceProfileId().id(id))
                .name(profileName);
        PageDataDeviceProfileInfo page = new PageDataDeviceProfileInfo().data(List.of(profile));
        when(tbClient.getDeviceProfileInfos(any(ThingsboardApi.GetDeviceProfileInfosArgs.class))).thenReturn(page);
    }

    private void mockCreatedOtaPackage(UUID id, String title, String version) throws Exception {
        OtaPackageInfo created = new OtaPackageInfo()
                .id(new OtaPackageId().id(id))
                .title(title)
                .version(version)
                .type(OtaPackageType.FIRMWARE);
        when(tbClient.saveOtaPackageInfo(any(ThingsboardApi.SaveOtaPackageInfoArgs.class))).thenReturn(created);
    }

    private static ThingsboardGateway.TbOtaUploadCommand sampleCommand() {
        byte[] fw = "dummy-esp32-firmware".getBytes(StandardCharsets.UTF_8);
        return new ThingsboardGateway.TbOtaUploadCommand(
                "ENV_NODE_V1",
                "ENV_NODE_V1",
                "smarthome-env-node",
                "1.0.0",
                "stable",
                "Initial release",
                "firmware.bin",
                fw,
                "a".repeat(64),
                Map.of("schema_version", "1.0"),
                "b".repeat(64)
        );
    }
}
