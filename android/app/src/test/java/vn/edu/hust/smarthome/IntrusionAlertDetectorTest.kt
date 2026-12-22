package vn.edu.hust.smarthome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.hust.smarthome.core.alert.IntrusionAlertDetector
import vn.edu.hust.smarthome.core.alert.IntrusionDecision
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry

class IntrusionAlertDetectorTest {

    @Test
    fun `triggers intrusion alarm on INTRUSION_MOTION alert and ignores DEVICE_OFFLINE`() {
        var now = 1_000_000L
        val detector = IntrusionAlertDetector(dedupWindowMs = 12_000L, clockMs = { now })

        val offline = LiveSecurityAlertEvent(
            localId = "alert-1",
            alertId = 1L,
            homeId = 1L,
            deviceId = "node-b",
            alertType = "DEVICE_OFFLINE",
            severity = AlertSeverityLevel.MEDIUM,
            message = "Thiết bị mất kết nối",
            rawContext = emptyMap(),
            createdAt = "2026-12-22T11:00:00Z"
        )
        assertEquals(IntrusionDecision.Ignore, detector.evaluateAlertEvent(offline, canSilenceDevice = true))

        val intrusion = LiveSecurityAlertEvent(
            localId = "alert-2",
            alertId = 2L,
            homeId = 1L,
            deviceId = "node-b",
            alertType = "INTRUSION_MOTION",
            severity = AlertSeverityLevel.CRITICAL,
            message = "Phát hiện chuyển động khi nhà ở chế độ AWAY",
            rawContext = mapOf("motion_detected" to "true"),
            createdAt = "2026-12-22T11:01:00Z"
        )
        val decision = detector.evaluateAlertEvent(intrusion, canSilenceDevice = true)
        assertTrue(decision is IntrusionDecision.Trigger)
        val alarm = (decision as IntrusionDecision.Trigger).alarm
        assertEquals("Cảnh báo đột nhập!", alarm.title)
        assertTrue(alarm.message.contains("chế độ Vắng nhà"))
        assertTrue(alarm.canSilenceDevice)
        assertFalse(alarm.isSimulatedTest)
    }

    @Test
    fun `triggers on AWAY plus motion telemetry rising edge and ignores HOME motion`() {
        var now = 2_000_000L
        val detector = IntrusionAlertDetector(dedupWindowMs = 12_000L, clockMs = { now })

        val homeMotion = LiveTelemetryEvent(
            eventType = "TELEMETRY",
            homeId = 1L,
            roomId = 2L,
            deviceId = "node-b",
            tbDeviceId = "tb-b",
            ts = "2026-12-22T11:02:00Z",
            rawValues = mapOf("security_mode" to "HOME", "motion_detected" to "true", "alarm_on" to "false"),
            environmentTelemetry = null,
            securityTelemetry = SecurityTelemetry(
                securityMode = "HOME",
                motionDetected = true,
                alarmOn = false,
                servoAngle = 0,
                eventType = "motion_detected",
                triggerSource = "pir",
                uptimeMs = 1000L
            )
        )
        assertEquals(IntrusionDecision.Ignore, detector.evaluateTelemetryEvent(homeMotion, canSilenceDevice = false))

        now += 1_000L
        val awayMotion = homeMotion.copy(
            ts = "2026-12-22T11:02:01Z",
            securityTelemetry = homeMotion.securityTelemetry!!.copy(
                securityMode = "AWAY",
                motionDetected = true,
                alarmOn = true,
                eventType = "alarm_triggered"
            )
        )
        val trigger = detector.evaluateTelemetryEvent(awayMotion, canSilenceDevice = false)
        assertTrue(trigger is IntrusionDecision.Trigger)
        assertEquals("Cảnh báo đột nhập!", (trigger as IntrusionDecision.Trigger).alarm.title)
        assertFalse(trigger.alarm.canSilenceDevice)

        // Duplicate steady-state telemetry 2s later does NOT re-trigger
        now += 2_000L
        val steadyAlarm = awayMotion.copy(
            securityTelemetry = awayMotion.securityTelemetry!!.copy(eventType = null)
        )
        assertEquals(IntrusionDecision.Ignore, detector.evaluateTelemetryEvent(steadyAlarm, canSilenceDevice = false))

        // Clearing alarm stops phone ringing automatically
        now += 3_000L
        val cleared = awayMotion.copy(
            securityTelemetry = awayMotion.securityTelemetry!!.copy(
                motionDetected = false,
                alarmOn = false,
                eventType = "alarm_cleared"
            )
        )
        assertEquals(IntrusionDecision.Clear("node-b"), detector.evaluateTelemetryEvent(cleared, canSilenceDevice = false))
    }

    @Test
    fun `deduplicates simultaneous alert and telemetry for same device within window`() {
        var now = 3_000_000L
        val detector = IntrusionAlertDetector(dedupWindowMs = 12_000L, clockMs = { now })

        val alertEvent = LiveSecurityAlertEvent(
            localId = "alert-9",
            alertId = 9L,
            homeId = 1L,
            deviceId = "node-b",
            alertType = "INTRUSION_MOTION",
            severity = AlertSeverityLevel.CRITICAL,
            message = "Security alert triggered",
            rawContext = emptyMap(),
            createdAt = "2026-12-22T11:05:00Z"
        )
        val first = detector.evaluateAlertEvent(alertEvent, canSilenceDevice = true)
        assertTrue(first is IntrusionDecision.Trigger)

        now += 1_500L
        val matchingTelemetry = LiveTelemetryEvent(
            eventType = "TELEMETRY",
            homeId = 1L,
            roomId = 2L,
            deviceId = "node-b",
            tbDeviceId = "tb-b",
            ts = "2026-12-22T11:05:01Z",
            rawValues = emptyMap(),
            environmentTelemetry = null,
            securityTelemetry = SecurityTelemetry(
                securityMode = "AWAY",
                motionDetected = true,
                alarmOn = true,
                servoAngle = 0,
                eventType = "alarm_triggered",
                triggerSource = "pir",
                uptimeMs = 1000L
            )
        )
        assertEquals(IntrusionDecision.Ignore, detector.evaluateTelemetryEvent(matchingTelemetry, canSilenceDevice = true))
    }
}
