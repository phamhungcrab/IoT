package vn.edu.hust.smarthome.data.repository

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.mapper.hasEnvironmentKeys
import vn.edu.hust.smarthome.data.remote.mapper.hasSecurityKeys
import vn.edu.hust.smarthome.data.remote.mapper.toEnvironmentTelemetry
import vn.edu.hust.smarthome.data.remote.mapper.toSecurityTelemetry
import vn.edu.hust.smarthome.data.remote.mapper.toTelemetryDisplayMap
import vn.edu.hust.smarthome.data.remote.ws.SmartHomeStompClient
import vn.edu.hust.smarthome.data.remote.ws.StompIncomingMessage
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.domain.repository.RealtimeRepository

class RealtimeRepositoryImpl(
    private val stompClient: SmartHomeStompClient,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : RealtimeRepository {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val localAlertIdSeq = AtomicLong(1L)

    override val connectionState: StateFlow<RealtimeConnectionState> = stompClient.connectionState
    override val lastErrorMessage: StateFlow<String?> = stompClient.lastErrorMessage

    private val _telemetryEvents = MutableSharedFlow<LiveTelemetryEvent>(extraBufferCapacity = 128)
    override val telemetryEvents: SharedFlow<LiveTelemetryEvent> = _telemetryEvents.asSharedFlow()

    private val _lifecycleEvents = MutableSharedFlow<LiveLifecycleEvent>(extraBufferCapacity = 64)
    override val lifecycleEvents: SharedFlow<LiveLifecycleEvent> = _lifecycleEvents.asSharedFlow()

    private val _alertEvents = MutableSharedFlow<LiveSecurityAlertEvent>(extraBufferCapacity = 64)
    override val alertEvents: SharedFlow<LiveSecurityAlertEvent> = _alertEvents.asSharedFlow()

    init {
        scope.launch {
            stompClient.messages.collect(::dispatchIncomingMessage)
        }
    }

    override fun observeHome(homeId: Long): Flow<Unit> = callbackFlow {
        val topics = listOf(
            "/topic/homes/$homeId/telemetry",
            "/topic/homes/$homeId/lifecycle",
            "/topic/homes/$homeId/alerts",
            "/user/queue/errors"
        )
        topics.forEach(stompClient::acquireSubscription)
        trySend(Unit)
        awaitClose {
            topics.forEach(stompClient::releaseSubscription)
        }
    }

    override fun observeDevice(homeId: Long, deviceId: String): Flow<Unit> = callbackFlow {
        val topics = listOf(
            "/topic/homes/$homeId/devices/$deviceId/telemetry",
            "/topic/homes/$homeId/lifecycle",
            "/user/queue/errors"
        )
        topics.forEach(stompClient::acquireSubscription)
        trySend(Unit)
        awaitClose {
            topics.forEach(stompClient::releaseSubscription)
        }
    }

    override fun disconnect() {
        stompClient.disconnect(clearSubscriptions = true)
    }

    private fun dispatchIncomingMessage(message: StompIncomingMessage) {
        if (message.destination == "/user/queue/errors") return
        val obj = runCatching {
            SmartHomeJson.parseToJsonElement(message.body) as? JsonObject
        }.getOrNull() ?: return

        val eventType = obj.optStr("event_type")?.uppercase().orEmpty()
        when {
            eventType == "TELEMETRY" || message.destination.endsWith("/telemetry") -> {
                parseTelemetryEvent(obj)?.let(_telemetryEvents::tryEmit)
            }
            eventType == "LIFECYCLE" || message.destination.endsWith("/lifecycle") -> {
                parseLifecycleEvent(obj)?.let(_lifecycleEvents::tryEmit)
            }
            eventType == "SECURITY_ALERT" || message.destination.endsWith("/alerts") -> {
                parseAlertEvent(obj)?.let(_alertEvents::tryEmit)
            }
        }
    }

    private fun parseTelemetryEvent(obj: JsonObject): LiveTelemetryEvent? {
        val deviceId = obj.optStr("device_id") ?: return null
        val homeId = obj.optLongVal("home_id") ?: return null
        val valuesObj = obj["values"] as? JsonObject
        val env = valuesObj?.takeIf { it.hasEnvironmentKeys() }?.toEnvironmentTelemetry()
        val sec = valuesObj?.takeIf { it.hasSecurityKeys() }?.toSecurityTelemetry()
        return LiveTelemetryEvent(
            eventType = obj.optStr("event_type") ?: "TELEMETRY",
            homeId = homeId,
            roomId = obj.optLongVal("room_id"),
            deviceId = deviceId,
            tbDeviceId = obj.optStr("tb_device_id"),
            ts = obj.optStr("ts"),
            rawValues = valuesObj?.toTelemetryDisplayMap().orEmpty(),
            environmentTelemetry = env,
            securityTelemetry = sec
        )
    }

    private fun parseLifecycleEvent(obj: JsonObject): LiveLifecycleEvent? {
        val deviceId = obj.optStr("device_id") ?: return null
        val homeId = obj.optLongVal("home_id") ?: return null
        val status = when (obj.optStr("connection_status")?.uppercase()) {
            "ONLINE" -> ConnectionStatus.ONLINE
            "OFFLINE" -> ConnectionStatus.OFFLINE
            else -> ConnectionStatus.UNKNOWN
        }
        return LiveLifecycleEvent(
            eventType = obj.optStr("event_type") ?: "LIFECYCLE",
            homeId = homeId,
            roomId = obj.optLongVal("room_id"),
            deviceId = deviceId,
            tbDeviceId = obj.optStr("tb_device_id"),
            connectionStatus = status,
            lastSeenAt = obj.optStr("last_seen_at"),
            ts = obj.optStr("ts")
        )
    }

    private fun parseAlertEvent(obj: JsonObject): LiveSecurityAlertEvent? {
        val homeId = obj.optLongVal("home_id") ?: return null
        val alertId = obj.optLongVal("alert_id")
        val severity = when (obj.optStr("severity")?.uppercase()) {
            "CRITICAL" -> AlertSeverityLevel.CRITICAL
            "HIGH" -> AlertSeverityLevel.HIGH
            "MEDIUM", "WARNING", "WARN" -> AlertSeverityLevel.MEDIUM
            "LOW" -> AlertSeverityLevel.LOW
            "INFO" -> AlertSeverityLevel.INFO
            else -> AlertSeverityLevel.UNKNOWN
        }
        val rawCtx = (obj["raw_context"] as? JsonObject)?.toTelemetryDisplayMap().orEmpty()
        val createdAt = obj.optStr("created_at") ?: obj.optStr("ts")
        val localId = alertId?.let { "alert-$it" } ?: "session-${localAlertIdSeq.getAndIncrement()}"
        return LiveSecurityAlertEvent(
            localId = localId,
            alertId = alertId,
            homeId = homeId,
            deviceId = obj.optStr("device_id"),
            alertType = obj.optStr("alert_type") ?: "SECURITY_ALERT",
            severity = severity,
            message = obj.optStr("message") ?: "Phát hiện sự kiện an ninh mới",
            rawContext = rawCtx,
            createdAt = createdAt
        )
    }

    private fun JsonObject.optStr(key: String): String? {
        val el: JsonElement = this[key] ?: return null
        if (el is JsonNull) return null
        val prim = el as? JsonPrimitive ?: return null
        return prim.content.takeIf { it.isNotBlank() && !(!prim.isString && it.equals("null", ignoreCase = true)) }
    }

    private fun JsonObject.optLongVal(key: String): Long? {
        val prim = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull } ?: return null
        return prim.longOrNull
    }
}
