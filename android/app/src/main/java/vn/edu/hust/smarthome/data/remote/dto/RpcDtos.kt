package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * `GET /smarthome/api/v1/devices/rpc/support?deviceId=...`
 * (DeviceRpcController on `origin/smarthome-backend`, deployed live on api.taika.id.vn).
 *
 * `rpc_schema` is the full `rpc-manifest.json` stored on ThingsBoard `OTA_PACKAGE`
 * `SERVER_SCOPE`. Backend may return it either as a JSON object or as a JSON string,
 * so it is kept as a raw [JsonElement] and normalized in the mapper.
 */
@Serializable
data class DeviceRpcSupportResponseDto(
    @SerialName("device_id")
    val deviceId: String = "",
    @SerialName("model_code")
    val modelCode: String? = null,
    @SerialName("ota_package_id")
    val otaPackageId: String? = null,
    @SerialName("firmware_title")
    val firmwareTitle: String? = null,
    @SerialName("firmware_version")
    val firmwareVersion: String? = null,
    @SerialName("manifest_hash")
    val manifestHash: String? = null,
    @SerialName("rpc_schema")
    val rpcSchema: JsonElement? = null
)

/** `POST /smarthome/api/v1/devices/rpc/command` request body. */
@Serializable
data class RpcCommandRequestDto(
    @SerialName("device_id")
    val deviceId: String,
    val method: String,
    val params: JsonObject = JsonObject(emptyMap())
)

/** `POST /smarthome/api/v1/devices/rpc/command` success payload. */
@Serializable
data class RpcCommandResponseDto(
    @SerialName("control_log_id")
    val controlLogId: Long? = null,
    @SerialName("device_id")
    val deviceId: String = "",
    val method: String = "",
    val status: String? = null,
    @SerialName("request_params")
    val requestParams: JsonObject? = null,
    @SerialName("response_payload")
    val responsePayload: JsonObject? = null,
    @SerialName("latency_ms")
    val latencyMs: Int? = null,
    @SerialName("executed_at")
    val executedAt: String? = null
)
