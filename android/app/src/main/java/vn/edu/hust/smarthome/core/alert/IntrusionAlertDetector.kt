package vn.edu.hust.smarthome.core.alert

import java.time.Instant
import java.util.Locale
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent

/**
 * User-controlled preferences for intrusion notifications and phone alarm siren.
 * Defaults to opt-in (`alertsEnabled = false`, `hasPromptedUser = false`) so the app
 * asks the user's permission before sending alerts or ringing the alarm.
 */
data class IntrusionAlertSettings(
    val alertsEnabled: Boolean = false,
    val sirenEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val hasPromptedUser: Boolean = false
)

/**
 * Represents an active intrusion / burglar alarm surfaced to the user via system notification,
 * ringing siren, and urgent in-app modal.
 */
data class ActiveIntrusionAlarm(
    val alarmKey: String,
    val homeId: Long,
    val deviceId: String?,
    val title: String,
    val message: String,
    val triggeredAt: String,
    val isSimulatedTest: Boolean = false,
    val canSilenceDevice: Boolean = false
)

/**
 * Pure-Kotlin filter & deduplicator for incoming `/topic/homes/{homeId}/alerts` events
 * pushed from ThingsBoard -> Kafka (`smarthome.security.alerts`) -> Spring Boot STOMP.
 */
class IntrusionAlertDetector(
    private val dedupWindowMs: Long = 12_000L,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()
    private val lastTriggeredMsByKey = HashMap<String, Long>()

    fun evaluateAlertEvent(
        event: LiveSecurityAlertEvent,
        canSilenceDevice: Boolean
    ): ActiveIntrusionAlarm? = synchronized(lock) {
        val type = event.alertType.trim().uppercase(Locale.ROOT)
        if (type == "DEVICE_OFFLINE") {
            return null
        }

        val isIntrusionType = type == "INTRUSION_MOTION" ||
            type == "ALARM_TRIGGERED" ||
            type == "INTRUSION" ||
            type == "DOOR_FORCED"
        val isHighSeverity = event.severity == AlertSeverityLevel.CRITICAL ||
            event.severity == AlertSeverityLevel.HIGH

        if (!isIntrusionType && !isHighSeverity) {
            return null
        }

        val dedupKey = event.deviceId?.takeIf { it.isNotBlank() }?.let { "dev:$it:$type" }
            ?: "home:${event.homeId}:$type"
        val now = clockMs()
        val prev = lastTriggeredMsByKey[dedupKey]
        if (prev != null && (now - prev) in 0 until dedupWindowMs) {
            return null
        }
        lastTriggeredMsByKey[dedupKey] = now

        val title = when (type) {
            "INTRUSION_MOTION", "INTRUSION" -> "Cảnh báo đột nhập!"
            "ALARM_TRIGGERED" -> "Báo động an ninh đang kêu!"
            else -> "Cảnh báo an ninh khẩn cấp!"
        }
        val cleanMessage = normalizeAlertMessage(event.message, type)
        val ts = event.createdAt?.takeIf { it.isNotBlank() } ?: Instant.ofEpochMilli(now).toString()

        ActiveIntrusionAlarm(
            alarmKey = "${event.localId}-$now",
            homeId = event.homeId,
            deviceId = event.deviceId,
            title = title,
            message = cleanMessage,
            triggeredAt = ts,
            isSimulatedTest = false,
            canSilenceDevice = canSilenceDevice && !event.deviceId.isNullOrBlank()
        )
    }

    fun reset() = synchronized(lock) {
        lastTriggeredMsByKey.clear()
    }

    private fun normalizeAlertMessage(raw: String?, alertType: String): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("Security alert triggered", ignoreCase = true)) {
            return when (alertType) {
                "INTRUSION_MOTION", "INTRUSION" ->
                    "Phát hiện chuyển động khi nhà đang ở chế độ Vắng nhà."
                "ALARM_TRIGGERED" ->
                    "Còi báo động an ninh trên thiết bị vừa được kích hoạt."
                else ->
                    "Phát hiện cảnh báo an ninh khẩn cấp trong nhà."
            }
        }
        return trimmed
            .replace("chế độ AWAY", "chế độ Vắng nhà", ignoreCase = true)
            .replace("mode AWAY", "chế độ Vắng nhà", ignoreCase = true)
    }
}
