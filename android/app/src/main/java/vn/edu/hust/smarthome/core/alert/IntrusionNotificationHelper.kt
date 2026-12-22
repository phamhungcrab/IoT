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
 * Manages high-priority Android notification channels and system notifications for intrusion alerts.
 * Includes a 1-tap "Tắt chuông" notification action handled by [IntrusionAlarmActionReceiver].
 */
class IntrusionNotificationHelper(context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannelsCreated() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (manager.getNotificationChannel(CHANNEL_URGENT_WITH_SOUND) == null) {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_URGENT_WITH_SOUND,
                "Cảnh báo đột nhập khẩn cấp",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Thông báo ngay lập tức khi phát hiện chuyển động bất thường hoặc còi báo động kích hoạt."
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 450L, 200L, 450L, 200L, 600L)
                setSound(alarmUri, audioAttrs)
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

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!alarm.deviceId.isNullOrBlank()) {
                putExtra(EXTRA_ALERT_DEVICE_ID, alarm.deviceId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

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
        val channelId = if (inAppSirenActive) CHANNEL_URGENT_SILENT else CHANNEL_URGENT_WITH_SOUND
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

    fun cancelIntrusionNotification() {
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID_INTRUSION)
        }
    }

    companion object {
        const val CHANNEL_URGENT_WITH_SOUND = "smarthome_intrusion_urgent_v1"
        const val CHANNEL_URGENT_SILENT = "smarthome_intrusion_silent_v1"
        const val NOTIFICATION_ID_INTRUSION = 9001
        const val EXTRA_ALERT_DEVICE_ID = "vn.edu.hust.smarthome.EXTRA_ALERT_DEVICE_ID"
        private const val REQUEST_CODE_OPEN_APP = 9101
        private const val REQUEST_CODE_STOP_SIREN = 9102
    }
}
