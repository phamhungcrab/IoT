package vn.edu.hust.smarthome.domain.model

data class DeviceQrPayload(
    val version: Int?,
    val serialNumber: String,
    val modelCode: String? = null,
    val certSerialHex: String? = null,
    val isStructuredJson: Boolean = false
)
