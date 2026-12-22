package vn.edu.hust.smarthome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.hust.smarthome.core.alert.IntrusionAlertDetector
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent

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
        assertNull(detector.evaluateAlertEvent(offline, canSilenceDevice = true))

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
        val alarm = detector.evaluateAlertEvent(intrusion, canSilenceDevice = true)
        assertNotNull(alarm)
        assertEquals("Cảnh báo đột nhập!", alarm!!.title)
        assertTrue(alarm.message.contains("chế độ Vắng nhà"))
        assertTrue(alarm.canSilenceDevice)
        assertFalse(alarm.isSimulatedTest)
    }

    @Test
    fun `deduplicates repeated Kafka alert events within window and allows re-trigger after window`() {
        var now = 3_000_000L
        val detector = IntrusionAlertDetector(dedupWindowMs = 12_000L, clockMs = { now })

        val alertEvent = LiveSecurityAlertEvent(
            localId = "alert-9",
            alertId = 9L,
            homeId = 1L,
            deviceId = "node-b",
            alertType = "ALARM_TRIGGERED",
            severity = AlertSeverityLevel.CRITICAL,
            message = "Security alert triggered",
            rawContext = emptyMap(),
            createdAt = "2026-12-22T11:05:00Z"
        )
        val first = detector.evaluateAlertEvent(alertEvent, canSilenceDevice = false)
        assertNotNull(first)
        assertEquals("Báo động an ninh đang kêu!", first!!.title)
        assertFalse(first.canSilenceDevice)

        now += 3_000L
        assertNull(detector.evaluateAlertEvent(alertEvent.copy(localId = "alert-10"), canSilenceDevice = false))

        now += 15_000L
        assertNotNull(detector.evaluateAlertEvent(alertEvent.copy(localId = "alert-11"), canSilenceDevice = false))
    }
}
