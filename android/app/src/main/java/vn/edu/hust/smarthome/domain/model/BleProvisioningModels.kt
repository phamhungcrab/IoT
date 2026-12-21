package vn.edu.hust.smarthome.domain.model

data class BleDiscoveredDevice(
    val address: String,
    val name: String,
    val serialHint: String?,
    val rssi: Int
)

data class BleDeviceInfo(
    val version: Int,
    val serialNumber: String,
    val modelCode: String,
    val devCertLen: Int,
    val interCertLen: Int,
    val chunkSize: Int,
    val devChunks: Int,
    val interChunks: Int
)

data class BleAttestationResult(
    val deviceInfo: BleDeviceInfo,
    val deviceCertBase64: String,
    val intermediateCertBase64: String,
    val signatureBase64: String
)

data class BleProvisionConfigPayload(
    val deviceName: String,
    val wifiSsid: String,
    val wifiPassword: String,
    val mqttHost: String,
    val mqttPort: Int,
    val accessToken: String
)

enum class BleProvisionErrorCode {
    BLUETOOTH_UNAVAILABLE,
    BLUETOOTH_OFF,
    PERMISSION_MISSING,
    SCAN_TIMEOUT,
    CONNECT_FAILED,
    SERVICE_NOT_FOUND,
    GATT_ERROR,
    SIGNING_FAILED,
    TIMEOUT,
    PROTOCOL_ERROR,
    CANCELLED
}

class BleProvisionException(
    val code: BleProvisionErrorCode,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

enum class BleProvisionPhase(val displayLabel: String) {
    IDLE("Sẵn sàng"),
    SCANNING("Đang tìm thiết bị ESP32…"),
    CONNECTING("Đang kết nối Bluetooth…"),
    READING_CERTS("Đang đọc chứng chỉ X.509…"),
    SIGNING_NONCE("Thiết bị đang ký mã xác thực…"),
    REGISTERING_BACKEND("Đang đăng ký với máy chủ…"),
    WRITING_CONFIG("Đang nạp cấu hình Wi-Fi & MQTT…"),
    WAITING_REBOOT("Đang chờ thiết bị lưu & khởi động lại…"),
    COMPLETED("Hoàn tất cài đặt thiết bị"),
    ERROR("Cài đặt chưa thành công")
}
