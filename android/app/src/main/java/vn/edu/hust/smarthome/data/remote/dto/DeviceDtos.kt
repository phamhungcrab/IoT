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
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)

@Serializable
data class CreateDeviceRequestDto(
    val id: String,
    @SerialName("home_id")
    val homeId: Long,
    @SerialName("room_id")
    val roomId: Long? = null,
    val name: String,
    @SerialName("tb_device_id")
    val tbDeviceId: String,
    @SerialName("tb_device_name")
    val tbDeviceName: String,
    @SerialName("device_type")
    val deviceType: String
)

@Serializable
data class UpdateDeviceRequestDto(
    val name: String,
    @SerialName("tb_device_id")
    val tbDeviceId: String,
    @SerialName("tb_device_name")
    val tbDeviceName: String,
    @SerialName("device_type")
    val deviceType: String,
    @SerialName("room_id")
    val roomId: Long? = null
)

@Serializable
data class PatchDeviceRequestDto(
    @SerialName("room_id")
    val roomId: Long? = null,
    @SerialName("clear_room")
    val clearRoom: Boolean? = null,
    val name: String? = null,
    @SerialName("tb_device_id")
    val tbDeviceId: String? = null,
    @SerialName("tb_device_name")
    val tbDeviceName: String? = null,
    @SerialName("device_type")
    val deviceType: String? = null
)
