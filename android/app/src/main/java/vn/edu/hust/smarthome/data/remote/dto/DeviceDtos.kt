package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class DeviceResponseDto(
    val id: String,
    @SerialName("home_id")
    val homeId: Long,
    @SerialName("room_id")
    val roomId: Long? = null,
    @SerialName("room_name")
    val roomName: String? = null,
    val name: String = "",
    @SerialName("tb_device_id")
    val tbDeviceId: String = "",
    @SerialName("tb_device_name")
    val tbDeviceName: String = "",
    @SerialName("serial_number")
    val serialNumber: String? = null,
    @SerialName("model_code")
    val modelCode: String? = null,
    @SerialName("cert_serial_number")
    val certSerialNumber: String? = null,
    @SerialName("device_type")
    val deviceType: String = "UNKNOWN",
    @SerialName("connection_status")
    val connectionStatus: String = "UNKNOWN",
    @SerialName("client_attributes")
    val clientAttributes: JsonObject? = null,
    @SerialName("latest_telemetry")
    val latestTelemetry: JsonObject? = null,
    @SerialName("last_telemetry_ts")
    val lastTelemetryTs: String? = null,
    @SerialName("last_seen_at")
    val lastSeenAt: String? = null,
    @SerialName("provisioned_at")
    val provisionedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)

@Serializable
data class UpdateDeviceRequestDto(
    val name: String,
    @SerialName("room_id")
    val roomId: Long? = null
)

@Serializable
data class PatchDeviceRequestDto(
    @SerialName("room_id")
    val roomId: Long? = null,
    @SerialName("clear_room")
    val clearRoom: Boolean? = null,
    val name: String? = null
)

@Serializable
data class ProvisionChallengeRequestDto(
    @SerialName("serial_number")
    val serialNumber: String
)

@Serializable
data class ProvisionChallengeResponseDto(
    val nonce: String = "",
    @SerialName("expires_in_seconds")
    val expiresInSeconds: Long = 180L
)

@Serializable
data class RegisterX509DeviceRequestDto(
    @SerialName("device_name")
    val deviceName: String,
    @SerialName("room_id")
    val roomId: Long? = null,
    val nonce: String,
    @SerialName("device_cert")
    val deviceCert: String,
    @SerialName("intermediate_cert")
    val intermediateCert: String? = null,
    val signature: String
)

@Serializable
data class ProvisionedDeviceCredentialsResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    @SerialName("tb_device_id")
    val tbDeviceId: String = "",
    @SerialName("serial_number")
    val serialNumber: String = "",
    @SerialName("model_code")
    val modelCode: String = "",
    @SerialName("device_type")
    val deviceType: String = "OTHER",
    @SerialName("mqtt_host")
    val mqttHost: String = "",
    @SerialName("mqtt_port")
    val mqttPort: Int = 8883,
    @SerialName("mqtt_scheme")
    val mqttScheme: String? = null,
    @SerialName("access_token")
    val accessToken: String = ""
)

@Serializable
data class RotateDeviceTokenResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    @SerialName("tb_device_id")
    val tbDeviceId: String = "",
    @SerialName("mqtt_host")
    val mqttHost: String = "",
    @SerialName("mqtt_port")
    val mqttPort: Int = 8883,
    @SerialName("access_token")
    val accessToken: String = "",
    @SerialName("rotated_at")
    val rotatedAt: String? = null
)

@Serializable
data class TelemetryPointResponseDto(
    val ts: String,
    val value: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
data class TelemetryHistoryResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    @SerialName("tb_device_id")
    val tbDeviceId: String = "",
    @SerialName("start_ts")
    val startTs: String = "",
    @SerialName("end_ts")
    val endTs: String = "",
    val agg: String = "NONE",
    @SerialName("interval_ms")
    val intervalMs: Long? = null,
    val series: Map<String, List<TelemetryPointResponseDto>> = emptyMap()
)

@Serializable
data class DeviceLatestTelemetryResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    val source: String = "",
    @SerialName("last_telemetry_ts")
    val lastTelemetryTs: String? = null,
    val values: JsonObject? = null
)

@Serializable
data class DeviceAttributesResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    val scope: String = "CLIENT_SCOPE",
    val attributes: JsonObject? = null
)
