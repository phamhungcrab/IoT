package vn.edu.hust.smarthome.core.qr

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import vn.edu.hust.smarthome.domain.model.DeviceQrPayload

object DeviceQrParser {
    private const val SUPPORTED_VERSION = 1
    private val SERIAL_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._:-]{1,63}$")

    private val tolerantJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /**
     * Parses QR code content matching backend `pki-cli` `qr_payload.json`:
     * `{"v":1,"sn":"node-a","mc":"ENV_NODE_V1","cert_sn":"..."}`.
     *
     * Optionally allows a plain serial string fallback when [allowRawSerialFallback] is true.
     */
    fun parse(rawContent: String, allowRawSerialFallback: Boolean = true): Result<DeviceQrPayload> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Mã QR trống hoặc không có dữ liệu."))
        }

        if (trimmed.startsWith("{")) {
            val obj = runCatching {
                tolerantJson.parseToJsonElement(trimmed) as? JsonObject
            }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Nội dung QR JSON không hợp lệ."))

            val version = (obj["v"] as? JsonPrimitive)?.intOrNull
            if (version != null && version != SUPPORTED_VERSION) {
                return Result.failure(
                    IllegalArgumentException("Phiên bản mã QR ($version) chưa được hỗ trợ.")
                )
            }

            val serial = (obj["sn"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                ?: (obj["serial_number"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
            if (serial.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Mã QR thiếu mã serial thiết bị (sn)."))
            }
            if (!SERIAL_REGEX.matches(serial)) {
                return Result.failure(IllegalArgumentException("Mã serial trong QR không hợp lệ."))
            }

            val modelCode = (obj["mc"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                ?.takeIf { it.isNotEmpty() }
            val certSerial = (obj["cert_sn"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                ?.takeIf { it.isNotEmpty() }

            return Result.success(
                DeviceQrPayload(
                    version = version ?: SUPPORTED_VERSION,
                    serialNumber = serial,
                    modelCode = modelCode,
                    certSerialHex = certSerial,
                    isStructuredJson = true
                )
            )
        }

        if (allowRawSerialFallback && SERIAL_REGEX.matches(trimmed)) {
            return Result.success(
                DeviceQrPayload(
                    version = null,
                    serialNumber = trimmed,
                    modelCode = null,
                    certSerialHex = null,
                    isStructuredJson = false
                )
            )
        }

        return Result.failure(
            IllegalArgumentException("Mã QR không đúng định dạng thiết bị SmartHome.")
        )
    }
}
