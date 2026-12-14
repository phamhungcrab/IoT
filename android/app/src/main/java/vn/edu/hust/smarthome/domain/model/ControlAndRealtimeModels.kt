package vn.edu.hust.smarthome.domain.model

sealed interface DeviceControlCommand {
    val rpcMethod: String
    val summaryLabel: String

    data class SetEnvironmentMode(val mode: String) : DeviceControlCommand {
        override val rpcMethod: String = "setMode"
        override val summaryLabel: String
            get() = if (mode.equals("AUTO", true)) "Chuyển sang chế độ Tự động" else "Chuyển sang chế độ Thủ công"
    }
    data class SetLamp(val enabled: Boolean) : DeviceControlCommand {
        override val rpcMethod: String = "setLamp"
        override val summaryLabel: String
            get() = if (enabled) "Bật đèn chiếu sáng" else "Tắt đèn chiếu sáng"
    }
    data class SetFan(val enabled: Boolean) : DeviceControlCommand {
        override val rpcMethod: String = "setFan"
        override val summaryLabel: String
            get() = if (enabled) "Bật quạt thông gió" else "Tắt quạt thông gió"
    }
    data class SetEnvironmentThresholds(val tempHighC: Double, val lightLowLux: Double) : DeviceControlCommand {
        override val rpcMethod: String = "setThresholds"
        override val summaryLabel: String
            get() = "Cập nhật ngưỡng tự động (${tempHighC.toInt()}°C • ${lightLowLux.toInt()} lux)"
    }
    data class SetSecurityMode(val mode: String) : DeviceControlCommand {
        override val rpcMethod: String = "setSecurityMode"
        override val summaryLabel: String
            get() = if (mode.equals("AWAY", true)) "Bật chế độ Vắng nhà" else "Chuyển về chế độ Ở nhà"
    }
    data class SetAlarm(val enabled: Boolean) : DeviceControlCommand {
        override val rpcMethod: String = "setAlarm"
        override val summaryLabel: String
            get() = if (enabled) "Bật còi cảnh báo" else "Tắt còi báo động"
    }
    data class SetDoorAngle(val angleDeg: Int) : DeviceControlCommand {
        override val rpcMethod: String = "setServoAngle"
        override val summaryLabel: String
            get() = if (angleDeg <= 5) "Đóng cửa (0°)" else "Mở cửa góc ${angleDeg.coerceIn(0, 180)}°"
    }
}

data class ControlCommandReceipt(
    val deviceId: String,
    val deviceName: String,
    val rpcMethod: String,
    val summaryLabel: String,
    val isSimulatedPreview: Boolean,
    val timestampEpochMs: Long
)

enum class RealtimeEventCategory { TELEMETRY, CONTROL, SECURITY }

data class RealtimeFeedEvent(
    val id: Long,
    val deviceId: String,
    val deviceName: String,
    val roomName: String?,
    val category: RealtimeEventCategory,
    val message: String,
    val timestampEpochMs: Long,
    val isSimulated: Boolean
)

data class HomeAutomationDraft(
    val envMode: String = "AUTO",
    val securityMode: String = "HOME",
    val tempHighC: Double = 30.0,
    val tempLowC: Double = 28.0,
    val lightLowLux: Double = 100.0,
    val lightHighLux: Double = 150.0
)
