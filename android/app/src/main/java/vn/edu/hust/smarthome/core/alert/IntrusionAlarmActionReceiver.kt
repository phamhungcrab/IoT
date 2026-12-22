package vn.edu.hust.smarthome.core.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import vn.edu.hust.smarthome.SmartHomeApplication

/**
 * Handles the 1-tap "Tắt chuông" action directly from the Android system notification.
 */
class IntrusionAlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_STOP_SIREN) return
        val app = context.applicationContext as? SmartHomeApplication ?: return
        app.appContainer.intrusionAlertCoordinator.dismissAlarm()
    }

    companion object {
        const val ACTION_STOP_SIREN = "vn.edu.hust.smarthome.action.STOP_INTRUSION_SIREN"
    }
}
