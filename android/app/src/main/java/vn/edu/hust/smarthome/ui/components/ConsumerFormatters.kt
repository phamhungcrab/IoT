package vn.edu.hust.smarthome.ui.components

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import vn.edu.hust.smarthome.core.config.AppEnvironment

private val DATE_ONLY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())

private val DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy • HH:mm", Locale.getDefault())

fun formatDateOnly(isoTimestamp: String?): String {
    val zoned = parseToLocalTime(isoTimestamp) ?: return "--"
    return DATE_ONLY_FORMATTER.format(zoned)
}

fun formatDateTimeFriendly(isoTimestamp: String?): String {
    val zoned = parseToLocalTime(isoTimestamp) ?: return "Chưa cập nhật"
    return DATE_TIME_FORMATTER.format(zoned)
}

private fun parseToLocalTime(raw: String?): LocalDateTime? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val zone = ZoneId.systemDefault()
    return try {
        Instant.parse(trimmed).atZone(zone).toLocalDateTime()
    } catch (_: Exception) {
        try {
            OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDateTime()
        } catch (_: Exception) {
            try {
                LocalDateTime.parse(trimmed)
            } catch (_: Exception) {
                null
            }
        }
    }
}

fun AppEnvironment.consumerLabel(): String = when (this) {
    AppEnvironment.DEVELOPMENT -> "Máy chủ nội bộ (Dự phòng)"
    AppEnvironment.TESTING -> "Máy chủ thử nghiệm"
    AppEnvironment.PRODUCTION -> "Máy chủ chính thức"
}

fun formatOperationMode(mode: String?): String = when (mode?.trim()?.uppercase(Locale.ROOT)) {
    "AUTO" -> "Tự động"
    "MANUAL" -> "Thủ công"
    null, "" -> "--"
    else -> mode.trim()
}

fun formatSecurityMode(mode: String?): String = when (mode?.trim()?.uppercase(Locale.ROOT)) {
    "HOME" -> "Ở nhà"
    "AWAY" -> "Vắng nhà"
    null, "" -> "--"
    else -> mode.trim()
}

fun formatSecurityEvent(eventType: String?): String = when (eventType?.trim()?.lowercase(Locale.ROOT)) {
    "alarm_triggered" -> "Phát hiện cảnh báo"
    "alarm_cleared" -> "Đã tắt cảnh báo"
    "security_mode_changed" -> "Đổi chế độ bảo vệ"
    "servo_moved" -> "Cửa thay đổi góc mở"
    "motion_detected" -> "Phát hiện chuyển động"
    "motion_cleared" -> "Hết chuyển động"
    null, "" -> "--"
    else -> eventType.trim().replace('_', ' ')
}

fun formatLightLux(lux: Double): String {
    val pattern = if (lux != 0.0 && kotlin.math.abs(lux) < 10.0) "%.1f lux" else "%.0f lux"
    return String.format(Locale.US, pattern, lux)
}

fun formatTriggerSource(source: String?): String = when (source?.trim()?.lowercase(Locale.ROOT)) {
    "edge_rule" -> "Tự động tại thiết bị"
    "pir" -> "Cảm biến chuyển động"
    "mqtt_command" -> "Điều khiển từ xa"
    "switch" -> "Công tắc trên thiết bị"
    "homeowner_app" -> "Ứng dụng Chủ nhà"
    null, "" -> "--"
    else -> source.trim().replace('_', ' ')
}

fun friendlyFieldLabel(rawKey: String): String = when (rawKey.trim()) {
    "username_or_email", "usernameOrEmail" -> "Tài khoản"
    "username" -> "Tên đăng nhập"
    "email" -> "Email"
    "full_name", "fullName" -> "Họ và tên"
    "password" -> "Mật khẩu"
    "current_password", "currentPassword" -> "Mật khẩu hiện tại"
    "new_password", "newPassword" -> "Mật khẩu mới"
    "id" -> "Mã thiết bị"
    "name" -> "Tên thiết bị"
    "home_id", "homeId" -> "Mã ngôi nhà"
    "room_id", "roomId" -> "Mã phòng"
    "tb_device_id", "tbDeviceId" -> "Mã liên kết thiết bị"
    "tb_device_name", "tbDeviceName" -> "Tên liên kết"
    "device_type", "deviceType" -> "Loại thiết bị"
    else -> rawKey.trim().replace('_', ' ')
}
