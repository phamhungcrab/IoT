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
                val epoch = trimmed.toLongOrNull() ?: return null
                val instant = when {
                    epoch >= 1_000_000_000_000L -> Instant.ofEpochMilli(epoch)
                    epoch >= 1_000_000_000L -> Instant.ofEpochSecond(epoch)
                    else -> return null
                }
                instant.atZone(zone).toLocalDateTime()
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
    "NIGHT" -> "Ban đêm"
    "DISARMED" -> "Đã tắt"
    null, "" -> "--"
    else -> mode.trim()
}

fun formatSecurityEvent(eventType: String?): String = when (eventType?.trim()?.lowercase(Locale.ROOT)) {
    "alarm_triggered" -> "Kích hoạt báo động"
    "alarm_cleared" -> "Đã tắt báo động"
    "security_mode_changed" -> "Đổi chế độ bảo vệ"
    "servo_moved" -> "Thay đổi góc mở cửa"
    "motion_detected" -> "Phát hiện chuyển động"
    "motion_cleared" -> "Hết chuyển động"
    "door_opened" -> "Cửa đã mở"
    "door_closed" -> "Cửa đã đóng"
    null, "" -> "--"
    else -> eventType.trim().replace('_', ' ')
}

fun formatLightLux(lux: Double): String {
    if (!lux.isFinite()) return "--"
    val pattern = if (lux != 0.0 && kotlin.math.abs(lux) < 10.0) "%.1f lux" else "%.0f lux"
    return String.format(Locale.US, pattern, lux)
}

fun formatTriggerSource(source: String?): String = when (source?.trim()?.lowercase(Locale.ROOT)) {
    "edge_rule" -> "Tự động tại thiết bị"
    "pir" -> "Cảm biến chuyển động"
    "mqtt_command", "rpc", "remote_command" -> "Điều khiển từ xa"
    "switch" -> "Công tắc trên thiết bị"
    "button" -> "Nút bấm trên thiết bị"
    "homeowner_app" -> "Ứng dụng Chủ nhà"
    "mobile_app", "app" -> "Ứng dụng di động"
    "schedule", "timer" -> "Lịch hẹn giờ"
    null, "" -> "--"
    else -> source.trim().replace('_', ' ')
}

fun friendlyFieldLabel(rawKey: String): String = when (rawKey.trim()) {
    "username_or_email", "usernameOrEmail", "identifier" -> "Tài khoản"
    "username" -> "Tên đăng nhập"
    "email" -> "Email"
    "full_name", "fullName" -> "Họ và tên"
    "password" -> "Mật khẩu"
    "confirm_password", "confirmPassword" -> "Nhập lại mật khẩu"
    "current_password", "currentPassword" -> "Mật khẩu hiện tại"
    "new_password", "newPassword" -> "Mật khẩu mới"
    "confirm_new_password", "confirmNewPassword" -> "Nhập lại mật khẩu mới"
    "id" -> "Mã thiết bị"
    "name" -> "Tên"
    "home_id", "homeId" -> "Mã nhà"
    "home_name", "homeName" -> "Tên nhà"
    "room_id", "roomId" -> "Mã phòng"
    "room_name", "roomName" -> "Tên phòng"
    "address" -> "Địa chỉ"
    "description" -> "Mô tả"
    "role", "home_role", "homeRole" -> "Vai trò"
    "serial_number", "serialNumber" -> "Mã thiết bị"
    "tb_device_id", "tbDeviceId" -> "Mã liên kết thiết bị"
    "tb_device_name", "tbDeviceName" -> "Tên liên kết thiết bị"
    "device_type", "deviceType" -> "Loại thiết bị"
    "message" -> "Lời nhắn"
    else -> rawKey.trim().replace('_', ' ')
}
