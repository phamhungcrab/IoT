package vn.edu.hust.smarthome.domain.model

enum class DeviceType { ENVIRONMENT, SECURITY, UNKNOWN }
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
    val isTelemetryStale: Boolean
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
    val tbDeviceId: String,
    val tbDeviceName: String,
    val deviceType: DeviceType,
    val roomId: Long?
)

data class PatchDeviceInput(
    val name: String? = null,
    val roomId: Long? = null,
    val clearRoom: Boolean? = null,
    val tbDeviceId: String? = null,
    val tbDeviceName: String? = null,
    val deviceType: DeviceType? = null
)

data class ServerHealthStatus(
    val isReachable: Boolean,
    val statusText: String,
    val latencyMs: Long,
    val checkedUrl: String,
    val errorDetail: String? = null
)
