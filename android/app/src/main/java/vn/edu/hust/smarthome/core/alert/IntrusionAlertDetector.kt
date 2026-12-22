package vn.edu.hust.smarthome.core.alert

import java.time.Instant
import java.util.Locale
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent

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

sealed interface IntrusionDecision {
    data class Trigger(val alarm: ActiveIntrusionAlarm) : IntrusionDecision
    data class Clear(val deviceId: String) : IntrusionDecision
    data object Ignore : IntrusionDecision
}

/**
 * Pure-Kotlin intrusion detector combining:
 * 1. Primary source: `/topic/homes/{homeId}/alerts` (`LiveSecurityAlertEvent`)
 * 2. Fallback / dual source: `/topic/homes/{homeId}/telemetry` (`LiveTelemetryEvent`)
 *    detecting rising-edge `alarm_on == true`, `security_mode == AWAY && motion_detected == true`,
 *    or explicit `event_type == alarm_triggered`, and auto-clearing on `alarm_on == false` /
 *    `alarm_cleared` / `HOME`.
 *
 * Includes per-device cross-source deduplication so receiving both `/alerts` and `/telemetry`
 * for the same burglary event rings once rather than spamming twice.
 */
class IntrusionAlertDetector(
    private val dedupWindowMs: Long = 12_000L,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()
    private val activeDeviceAlarms = LinkedHashSet<String>()
    private val lastTriggeredMsByKey = HashMap<String, Long>()

    fun evaluateAlertEvent(
        event: LiveSecurityAlertEvent,
        canSilenceDevice: Boolean
    ): IntrusionDecision = synchronized(lock) {
        val type = event.alertType.trim().uppercase(Locale.ROOT)
        if (type == "DEVICE_OFFLINE") {
            return IntrusionDecision.Ignore
        }

        val isIntrusionType = type == "INTRUSION_MOTION" ||
            type == "ALARM_TRIGGERED" ||
            type == "INTRUSION" ||
            type == "DOOR_FORCED"
        val isHighSeverity = event.severity == AlertSeverityLevel.CRITICAL ||
            event.severity == AlertSeverityLevel.HIGH

        if (!isIntrusionType && !isHighSeverity) {
            return IntrusionDecision.Ignore
        }

        val dedupKey = event.deviceId?.takeIf { it.isNotBlank() }?.let { "dev:$it" }
            ?: "home:${event.homeId}:$type"
        val now = clockMs()
        if (isWithinDedupWindowLocked(dedupKey, now)) {
            return IntrusionDecision.Ignore
        }
        lastTriggeredMsByKey[dedupKey] = now
        event.deviceId?.takeIf { it.isNotBlank() }?.let { activeDeviceAlarms.add(it) }

        val title = when (type) {
            "INTRUSION_MOTION", "INTRUSION" -> "Cảnh báo đột nhập!"
            "ALARM_TRIGGERED" -> "Báo động an ninh đang kêu!"
            else -> "Cảnh báo an ninh khẩn cấp!"
        }
        val cleanMessage = normalizeAlertMessage(event.message, type)
        val ts = event.createdAt?.takeIf { it.isNotBlank() } ?: Instant.ofEpochMilli(now).toString()

        IntrusionDecision.Trigger(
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
        )
    }

    fun evaluateTelemetryEvent(
        event: LiveTelemetryEvent,
        canSilenceDevice: Boolean
    ): IntrusionDecision = synchronized(lock) {
        val sec = event.securityTelemetry ?: return IntrusionDecision.Ignore
        val deviceId = event.deviceId.takeIf { it.isNotBlank() } ?: return IntrusionDecision.Ignore

        val mode = sec.securityMode?.trim()?.uppercase(Locale.ROOT)
        val eventType = sec.eventType?.trim()?.lowercase(Locale.ROOT)
        val isAway = mode == "AWAY"
        val isHomeOrDisarmed = mode == "HOME" || mode == "DISARMED"
        val motionDetected = sec.motionDetected == true
        val alarmOn = sec.alarmOn == true
        val alarmExplicitlyOff = sec.alarmOn == false

        val isIntrusionNow = alarmOn ||
            (isAway && motionDetected) ||
            eventType == "alarm_triggered"

        if (isIntrusionNow) {
            val wasActive = activeDeviceAlarms.contains(deviceId)
            activeDeviceAlarms.add(deviceId)

            val shouldFire = !wasActive || eventType == "alarm_triggered"
            if (!shouldFire) {
                return IntrusionDecision.Ignore
            }

            val dedupKey = "dev:$deviceId"
            val now = clockMs()
            if (isWithinDedupWindowLocked(dedupKey, now)) {
                return IntrusionDecision.Ignore
            }
            lastTriggeredMsByKey[dedupKey] = now

            val (title, message) = when {
                isAway && motionDetected ->
                    "Cảnh báo đột nhập!" to "Phát hiện chuyển động bất thường khi nhà đang ở chế độ Vắng nhà."
                isAway && alarmOn ->
                    "Cảnh báo đột nhập!" to "Báo động an ninh đã kích hoạt khi nhà đang ở chế độ Vắng nhà."
                else ->
                    "Báo động an ninh đang kêu!" to "Còi báo động trên thiết bị an ninh vừa được kích hoạt."
            }

            val ts = event.ts?.takeIf { it.isNotBlank() } ?: Instant.ofEpochMilli(now).toString()
            return IntrusionDecision.Trigger(
                ActiveIntrusionAlarm(
                    alarmKey = "tel-$deviceId-$now",
                    homeId = event.homeId,
                    deviceId = deviceId,
                    title = title,
                    message = message,
                    triggeredAt = ts,
                    isSimulatedTest = false,
                    canSilenceDevice = canSilenceDevice
                )
            )
        }

        val isCleared = alarmExplicitlyOff || eventType == "alarm_cleared" || isHomeOrDisarmed
        if (isCleared) {
            val wasActive = activeDeviceAlarms.remove(deviceId)
            if (wasActive || eventType == "alarm_cleared") {
                return IntrusionDecision.Clear(deviceId)
            }
        }

        return IntrusionDecision.Ignore
    }

    fun clearDeviceState(deviceId: String?) = synchronized(lock) {
        if (!deviceId.isNullOrBlank()) {
            activeDeviceAlarms.remove(deviceId)
        }
    }

    fun reset() = synchronized(lock) {
        activeDeviceAlarms.clear()
        lastTriggeredMsByKey.clear()
    }

    private fun isWithinDedupWindowLocked(key: String, nowMs: Long): Boolean {
        val prev = lastTriggeredMsByKey[key] ?: return false
        return (nowMs - prev) in 0 until dedupWindowMs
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
