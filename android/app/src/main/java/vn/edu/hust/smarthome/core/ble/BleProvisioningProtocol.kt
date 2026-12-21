package vn.edu.hust.smarthome.core.ble

import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import vn.edu.hust.smarthome.domain.model.BleDeviceInfo
import vn.edu.hust.smarthome.domain.model.BleProvisionConfigPayload
import vn.edu.hust.smarthome.domain.model.BleProvisionErrorCode
import vn.edu.hust.smarthome.domain.model.BleProvisionException

/**
 * Pure-Kotlin mirror of synced firmware `ble_provisioning_protocol.{h,cpp}` (commit `44de425`).
 * Zero Android dependencies so chunking/framing/JSON codecs are unit-tested on JVM.
 */
object BleProvisioningProtocol {
    const val SERVICE_UUID_STR = "e7b50001-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_DEVICE_INFO_UUID_STR = "e7b50002-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_CHALLENGE_NONCE_UUID_STR = "e7b50003-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_DEVICE_CERT_UUID_STR = "e7b50004-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_INTERMEDIATE_CERT_UUID_STR = "e7b50005-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_NONCE_SIGNATURE_UUID_STR = "e7b50006-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_PROVISION_CONFIG_UUID_STR = "e7b50007-8c3a-4f1b-9a2d-504d48390000"
    const val CHAR_PROVISION_STATUS_UUID_STR = "e7b50008-8c3a-4f1b-9a2d-504d48390000"

    val SERVICE_UUID: UUID = UUID.fromString(SERVICE_UUID_STR)
    val CHAR_DEVICE_INFO_UUID: UUID = UUID.fromString(CHAR_DEVICE_INFO_UUID_STR)
    val CHAR_CHALLENGE_NONCE_UUID: UUID = UUID.fromString(CHAR_CHALLENGE_NONCE_UUID_STR)
    val CHAR_DEVICE_CERT_UUID: UUID = UUID.fromString(CHAR_DEVICE_CERT_UUID_STR)
    val CHAR_INTERMEDIATE_CERT_UUID: UUID = UUID.fromString(CHAR_INTERMEDIATE_CERT_UUID_STR)
    val CHAR_NONCE_SIGNATURE_UUID: UUID = UUID.fromString(CHAR_NONCE_SIGNATURE_UUID_STR)
    val CHAR_PROVISION_CONFIG_UUID: UUID = UUID.fromString(CHAR_PROVISION_CONFIG_UUID_STR)
    val CHAR_PROVISION_STATUS_UUID: UUID = UUID.fromString(CHAR_PROVISION_STATUS_UUID_STR)
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val ADV_NAME_PREFIX = "SmartHome-"
    const val REQUESTED_MTU = 512
    const val DEFAULT_CERT_CHUNK_SIZE = 400
    const val MAX_CONFIG_JSON_BYTES = 512
    const val MAX_CONFIG_WRITE_CHUNK_BYTES = 180
    const val MAX_NONCE_BYTES = 128

    private val json = Json { ignoreUnknownKeys = true }

    fun serialHintFromAdvertisedName(name: String?): String? {
        val trimmed = name?.trim().orEmpty()
        if (!trimmed.startsWith(ADV_NAME_PREFIX)) return null
        return trimmed.removePrefix(ADV_NAME_PREFIX).takeIf { it.isNotBlank() }
    }

    fun parseDeviceInfoJson(rawUtf8: ByteArray): BleDeviceInfo {
        val text = rawUtf8.toString(StandardCharsets.UTF_8).trim()
        val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: throw BleProvisionException(
                BleProvisionErrorCode.PROTOCOL_ERROR,
                "Không đọc được thông tin thiết bị (DEVICE_INFO JSON không hợp lệ)."
            )

        val version = (obj["v"] as? JsonPrimitive)?.intOrNull ?: 1
        val sn = (obj["sn"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val mc = (obj["mc"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val devLen = (obj["dev_len"] as? JsonPrimitive)?.intOrNull ?: 0
        val interLen = (obj["inter_len"] as? JsonPrimitive)?.intOrNull ?: 0
        val chunkSize = (obj["chunk"] as? JsonPrimitive)?.intOrNull ?: DEFAULT_CERT_CHUNK_SIZE
        val devChunks = (obj["dev_chunks"] as? JsonPrimitive)?.intOrNull ?: chunkCount(devLen, chunkSize)
        val interChunks = (obj["inter_chunks"] as? JsonPrimitive)?.intOrNull ?: chunkCount(interLen, chunkSize)

        if (sn.isBlank() || devChunks <= 0) {
            throw BleProvisionException(
                BleProvisionErrorCode.PROTOCOL_ERROR,
                "DEVICE_INFO thiếu mã serial hoặc số mảnh chứng chỉ."
            )
        }

        return BleDeviceInfo(
            version = version,
            serialNumber = sn,
            modelCode = mc,
            devCertLen = devLen,
            interCertLen = interLen,
            chunkSize = chunkSize.coerceAtLeast(1),
            devChunks = devChunks,
            interChunks = interChunks.coerceAtLeast(0)
        )
    }

    fun chunkCount(totalLen: Int, chunkSize: Int = DEFAULT_CERT_CHUNK_SIZE): Int {
        if (totalLen <= 0 || chunkSize <= 0) return 0
        return (totalLen + chunkSize - 1) / chunkSize
    }

    fun encodeChunkIndex(index: Int): ByteArray {
        require(index >= 0) { "Chunk index must be non-negative" }
        return index.toString().toByteArray(StandardCharsets.US_ASCII)
    }

    fun encodeNonce(nonce: String): ByteArray {
        val bytes = nonce.trim().toByteArray(StandardCharsets.UTF_8)
        if (bytes.isEmpty() || bytes.size > MAX_NONCE_BYTES) {
            throw BleProvisionException(
                BleProvisionErrorCode.PROTOCOL_ERROR,
                "Mã xác thực (nonce) có độ dài không hợp lệ (${bytes.size} bytes)."
            )
        }
        return bytes
    }

    fun buildProvisionConfigJson(payload: BleProvisionConfigPayload): ByteArray {
        val obj = buildJsonObject {
            put("device_name", payload.deviceName.trim())
            put("wifi_ssid", payload.wifiSsid)
            put("wifi_password", payload.wifiPassword)
            put("mqtt_host", payload.mqttHost.trim())
            put("mqtt_port", payload.mqttPort)
            put("access_token", payload.accessToken.trim())
        }
        val bytes = obj.toString().toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_CONFIG_JSON_BYTES) {
            throw BleProvisionException(
                BleProvisionErrorCode.PROTOCOL_ERROR,
                "Cấu hình Wi-Fi/MQTT quá dài (${bytes.size}/$MAX_CONFIG_JSON_BYTES bytes). Hãy rút ngắn tên thiết bị hoặc tên Wi-Fi."
            )
        }
        return bytes
    }

    fun splitConfigChunks(
        bytes: ByteArray,
        negotiatedMtu: Int? = null,
        maxChunkBytes: Int = MAX_CONFIG_WRITE_CHUNK_BYTES
    ): List<ByteArray> {
        val safeMtuChunk = negotiatedMtu?.let { (it - 3).coerceAtLeast(20) } ?: maxChunkBytes
        val chunkSize = minOf(maxChunkBytes, safeMtuChunk).coerceAtLeast(20)
        if (bytes.isEmpty()) return emptyList()
        val result = ArrayList<ByteArray>((bytes.size + chunkSize - 1) / chunkSize)
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + chunkSize, bytes.size)
            result.add(bytes.copyOfRange(offset, end))
            offset = end
        }
        return result
    }
}
