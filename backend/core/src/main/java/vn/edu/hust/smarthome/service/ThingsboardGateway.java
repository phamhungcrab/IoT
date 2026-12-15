package vn.edu.hust.smarthome.service;

public interface ThingsboardGateway {

    record TbProvisionCommand(
            String serialNumber,
            String deviceName,
            String tbProfileType,
            Long homeId,
            String modelCode,
            String certSerialNumber,
            String tbCustomerId
    ) {
    }

    record TbProvisionResult(
            String tbDeviceId,
            String tbDeviceName,
            String accessToken
    ) {
    }

    TbProvisionResult provisionDevice(TbProvisionCommand command);

    String rotateAccessToken(String tbDeviceId);

    void deleteDeviceSafely(String tbDeviceId);
}
