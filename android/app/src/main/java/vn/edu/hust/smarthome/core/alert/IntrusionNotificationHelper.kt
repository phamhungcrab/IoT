package vn.edu.hust.smarthome.core.alert

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vn.edu.hust.smarthome.MainActivity
import vn.edu.hust.smarthome.R

/**
 * Manages high-priority Android notification channels matching Backend `SmarthomeProperties.Fcm`:
 * - [CHANNEL_SECURITY_CRITICAL] (`smarthome_security_critical`): urgent alarm sound + strong vibration
 *   (used by both background FCM CRITICAL pushes and local intrusion alerts).
 * - [CHANNEL_SECURITY_DEFAULT] (`smarthome_security_alerts`): default alert sound for warnings/advisories.
 * - [CHANNEL_URGENT_SILENT]: silent heads-up channel used while [IntrusionSirenPlayer] plays the looping alarm.
 */
class IntrusionNotificationHelper(context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannelsCreated() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (manager.getNotificationChannel(CHANNEL_SECURITY_CRITICAL) == null) {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_SECURITY_CRITICAL,
                "Cảnh báo đột nhập khẩn cấp",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Chuông báo động khẩn cấp khi phát hiện chuyển động ở chế độ Vắng nhà hoặc còi an ninh kích hoạt (kể cả khi tắt ứng dụng)."
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 500L, 250L, 500L, 250L, 700L)
                setSound(alarmUri, audioAttrs)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_SECURITY_DEFAULT) == null) {
            val notifUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_SECURITY_DEFAULT,
                "Cảnh báo an ninh & môi trường",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Thông báo cảnh báo nhiệt độ, độ ẩm, ánh sáng hoặc trạng thái an ninh."
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 350L, 180L, 350L)
                setSound(notifUri, audioAttrs)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_URGENT_SILENT) == null) {
            val channel = NotificationChannel(
                CHANNEL_URGENT_SILENT,
                "Cảnh báo đột nhập (Kèm chuông trong ứng dụng)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Hiển thị thông báo nổi khẩn cấp khi ứng dụng đang phát chuông báo động riêng."
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showIntrusionNotification(
        alarm: ActiveIntrusionAlarm,
        inAppSirenActive: Boolean
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannelsCreated()

        val contentPendingIntent = buildOpenDevicePendingIntent(alarm.deviceId, REQUEST_CODE_OPEN_APP)

        val stopIntent = Intent(appContext, IntrusionAlarmActionReceiver::class.java).apply {
            action = IntrusionAlarmActionReceiver.ACTION_STOP_SIREN
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_STOP_SIREN,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // When our dedicated looping siren is playing, use the silent channel to avoid overlapping chimes.
        val channelId = if (inAppSirenActive) CHANNEL_URGENT_SILENT else CHANNEL_SECURITY_CRITICAL
        val titleText = if (alarm.isSimulatedTest) "[Thử nghiệm] ${alarm.title}" else alarm.title

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(alarm.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alarm.message))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOngoing(inAppSirenActive)
            .setSilent(inAppSirenActive)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_lock_silent_mode,
                if (inAppSirenActive) "Tắt chuông" else "Đã xem",
                stopPendingIntent
            )
            .build()

        return runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID_INTRUSION, notification)
            true
        }.getOrDefault(false)
    }

    fun showAdvisoryNotification(
        title: String,
        message: String,
        deviceId: String?
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannelsCreated()

        val contentPendingIntent = buildOpenDevicePendingIntent(deviceId, REQUEST_CODE_OPEN_ADVISORY)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_SECURITY_DEFAULT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        return runCatching {
            val id = NOTIFICATION_ID_ADVISORY_BASE + ((deviceId?.hashCode() ?: title.hashCode()) and 0xFF)
            NotificationManagerCompat.from(appContext).notify(id, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelIntrusionNotification() {
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID_INTRUSION)
        }
    }

    private fun buildOpenDevicePendingIntent(deviceId: String?, requestCode: Int): PendingIntent {
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!deviceId.isNullOrBlank()) {
                putExtra(EXTRA_ALERT_DEVICE_ID, deviceId)
            }
        }
        return PendingIntent.getActivity(
            appContext,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        /** Matches Backend `SmarthomeProperties.Fcm.androidChannelCritical`. */
        const val CHANNEL_SECURITY_CRITICAL = "smarthome_security_critical"

        /** Matches Backend `SmarthomeProperties.Fcm.androidChannelDefault`. */
        const val CHANNEL_SECURITY_DEFAULT = "smarthome_security_alerts"

        /** Silent heads-up channel while in-app alarm siren plays. */
        const val CHANNEL_URGENT_SILENT = "smarthome_intrusion_silent_v1"

        const val NOTIFICATION_ID_INTRUSION = 9001
        private const val NOTIFICATION_ID_ADVISORY_BASE = 9200
        const val EXTRA_ALERT_DEVICE_ID = "vn.edu.hust.smarthome.EXTRA_ALERT_DEVICE_ID"
        private const val REQUEST_CODE_OPEN_APP = 9101
        private const val REQUEST_CODE_STOP_SIREN = 9102
        private const val REQUEST_CODE_OPEN_ADVISORY = 9103
    }
}
