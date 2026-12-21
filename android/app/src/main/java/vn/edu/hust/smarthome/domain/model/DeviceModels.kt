package vn.edu.hust.smarthome.domain.model

enum class DeviceType { ENVIRONMENT, SECURITY, OTHER, UNKNOWN }
enum class ConnectionStatus { ONLINE, OFFLINE, UNKNOWN }
enum class SensorHealth { OK, DEGRADED, FAULT, UNKNOWN }

data class EnvironmentTelemetry(
    val temperatureC: Double?,
    val humidityPct: Double?,
    val lightLux: Double?,
    val lightRaw: Int?,
    val lampOn: Boolean?,
    val fanOn: Boolean?,
    val mode: String?,
    val sensorHealth: SensorHealth,
    val uptimeMs: Long?
)

data class SecurityTelemetry(
    val securityMode: String?,
    val motionDetected: Boolean?,
    val alarmOn: Boolean?,
    val servoAngle: Int?,
    val eventType: String?,
    val triggerSource: String?,
    val uptimeMs: Long?
)

data class DeviceAttributes(
    val nodeId: String?,
    val role: String?,
    val env: String?,
    val tempSensor: String?,
    val lightSensor: String?,
    val firmwareVersion: String?,
    val tbDeviceName: String?,
    val tlsEnabled: Boolean?,
    val rawAttributes: Map<String, String>
)

data class SmartDevice(
    val id: String,
    val homeId: Long,
    val roomId: Long?,
    val roomName: String?,
    val name: String,
    val tbDeviceId: String,
    val tbDeviceName: String,
    val deviceType: DeviceType,
    val connectionStatus: ConnectionStatus,
    val attributes: DeviceAttributes,
    val environmentTelemetry: EnvironmentTelemetry?,
    val securityTelemetry: SecurityTelemetry?,
    val rawTelemetry: Map<String, String>,
    val lastTelemetryTs: String?,
    val lastSeenAt: String?,
    val createdAt: String?,
    val updatedAt: String?,
    val isTelemetryStale: Boolean,
    val serialNumber: String? = null,
    val modelCode: String? = null,
    val certSerialNumber: String? = null,
    val provisionedAt: String? = null
)

data class TelemetrySamplePoint(
    val timestampEpochMs: Long,
    val label: String,
    val temperatureC: Double?,
    val humidityPct: Double?,
    val lightValue: Double?
)

data class DerivedRoomSummary(
    val roomId: Long?,
    val displayName: String,
    val totalDevices: Int,
    val onlineDevices: Int
)

data class DeviceQueryFilter(
    val homeId: Long? = null,
    val roomId: Long? = null,
    val deviceType: DeviceType? = null,
    val connectionStatus: ConnectionStatus? = null,
    val keyword: String? = null,
    val page: Int = 0,
    val size: Int = 20,
    val sort: String = "createdAt,desc"
)

data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
    val hasNext: Boolean
)

data class CreateDeviceInput(
    val id: String,
    val homeId: Long,
    val roomId: Long?,
    val name: String,
    val tbDeviceId: String,
    val tbDeviceName: String,
    val deviceType: DeviceType
)

data class UpdateDeviceInput(
    val name: String,
    val roomId: Long? = null
)

data class PatchDeviceInput(
    val name: String? = null,
    val roomId: Long? = null,
    val clearRoom: Boolean? = null
)

data class ServerHealthStatus(
    val isReachable: Boolean,
    val statusText: String,
    val latencyMs: Long,
    val checkedUrl: String,
    val errorDetail: String? = null
)

enum class TelemetryHistoryAgg(val wireValue: String) {
    NONE("NONE"),
    MIN("MIN"),
    MAX("MAX"),
    AVG("AVG"),
    SUM("SUM"),
    COUNT("COUNT")
}

enum class TelemetryAttributeScope(val wireValue: String, val displayLabel: String) {
    CLIENT_SCOPE("CLIENT_SCOPE", "Thiết bị gửi (Client)"),
    SHARED_SCOPE("SHARED_SCOPE", "Cấu hình chung (Shared)"),
    SERVER_SCOPE("SERVER_SCOPE", "Máy chủ (Server)")
}

data class TelemetryHistorySeriesPoint(
    val ts: String,
    val epochMs: Long,
    val numericValue: Double?,
    val rawValue: String
)

data class DeviceTelemetryHistory(
    val deviceId: String,
    val tbDeviceId: String,
    val startTs: String,
    val endTs: String,
    val agg: String,
    val intervalMs: Long?,
    val series: Map<String, List<TelemetryHistorySeriesPoint>>
)

data class DeviceLatestTelemetry(
    val deviceId: String,
    val source: String,
    val lastTelemetryTs: String?,
    val rawValues: Map<String, String>,
    val environmentTelemetry: EnvironmentTelemetry?,
    val securityTelemetry: SecurityTelemetry?
)

data class DeviceScopeAttributes(
    val deviceId: String,
    val scope: String,
    val attributes: Map<String, String>
)
