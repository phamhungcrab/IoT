package vn.edu.hust.smarthome.domain.model

enum class RealtimeConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

enum class AlertSeverityLevel {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW,
    INFO,
    UNKNOWN
}

data class LiveTelemetryEvent(
    val eventType: String,
    val homeId: Long,
    val roomId: Long?,
    val deviceId: String,
    val tbDeviceId: String?,
    val ts: String?,
    val rawValues: Map<String, String>,
    val environmentTelemetry: EnvironmentTelemetry?,
    val securityTelemetry: SecurityTelemetry?
)

data class LiveLifecycleEvent(
    val eventType: String,
    val homeId: Long,
    val roomId: Long?,
    val deviceId: String,
    val tbDeviceId: String?,
    val connectionStatus: ConnectionStatus,
    val lastSeenAt: String?,
    val ts: String?
)

data class LiveSecurityAlertEvent(
    val localId: String,
    val alertId: Long?,
    val homeId: Long,
    val deviceId: String?,
    val alertType: String,
    val severity: AlertSeverityLevel,
    val message: String,
    val rawContext: Map<String, String>,
    val createdAt: String?
)

sealed interface RealtimeStreamEvent {
    data class Telemetry(val event: LiveTelemetryEvent) : RealtimeStreamEvent
    data class Lifecycle(val event: LiveLifecycleEvent) : RealtimeStreamEvent
    data class SecurityAlert(val event: LiveSecurityAlertEvent) : RealtimeStreamEvent
    data class ServerError(val message: String) : RealtimeStreamEvent
}

fun SmartDevice.applyLiveTelemetry(event: LiveTelemetryEvent): SmartDevice {
    val mergedRaw = LinkedHashMap<String, String>(rawTelemetry)
    mergedRaw.putAll(event.rawValues)

    val mergedEnv = when {
        event.environmentTelemetry != null -> {
            val incoming = event.environmentTelemetry
            val existing = environmentTelemetry
            EnvironmentTelemetry(
                temperatureC = incoming.temperatureC ?: existing?.temperatureC,
                humidityPct = incoming.humidityPct ?: existing?.humidityPct,
                lightLux = incoming.lightLux ?: existing?.lightLux,
                lightRaw = incoming.lightRaw ?: existing?.lightRaw,
                lampOn = incoming.lampOn ?: existing?.lampOn,
                fanOn = incoming.fanOn ?: existing?.fanOn,
                mode = incoming.mode ?: existing?.mode,
                sensorHealth = incoming.sensorHealth.takeIf { it != SensorHealth.UNKNOWN }
                    ?: existing?.sensorHealth
                    ?: SensorHealth.UNKNOWN,
                uptimeMs = incoming.uptimeMs ?: existing?.uptimeMs
            )
        }
        else -> environmentTelemetry
    }

    val mergedSec = when {
        event.securityTelemetry != null -> {
            val incoming = event.securityTelemetry
            val existing = securityTelemetry
            SecurityTelemetry(
                securityMode = incoming.securityMode ?: existing?.securityMode,
                motionDetected = incoming.motionDetected ?: existing?.motionDetected,
                alarmOn = incoming.alarmOn ?: existing?.alarmOn,
                servoAngle = incoming.servoAngle ?: existing?.servoAngle,
                eventType = incoming.eventType ?: existing?.eventType,
                triggerSource = incoming.triggerSource ?: existing?.triggerSource,
                uptimeMs = incoming.uptimeMs ?: existing?.uptimeMs
            )
        }
        else -> securityTelemetry
    }

    return copy(
        connectionStatus = if (connectionStatus == ConnectionStatus.UNKNOWN) ConnectionStatus.ONLINE else connectionStatus,
        environmentTelemetry = mergedEnv,
        securityTelemetry = mergedSec,
        rawTelemetry = mergedRaw,
        lastTelemetryTs = event.ts ?: lastTelemetryTs,
        lastSeenAt = event.ts ?: lastSeenAt,
        isTelemetryStale = false
    )
}

fun SmartDevice.applyLiveLifecycle(event: LiveLifecycleEvent): SmartDevice {
    return copy(
        connectionStatus = event.connectionStatus,
        lastSeenAt = event.lastSeenAt ?: event.ts ?: lastSeenAt
    )
}
