package vn.edu.hust.smarthome

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import vn.edu.hust.smarthome.core.alert.IntrusionNotificationHelper
import vn.edu.hust.smarthome.ui.navigation.SmartHomeApp

class MainActivity : ComponentActivity() {
    private var pendingAlertDeviceId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractAlertDeviceId(intent)
        val container = (application as SmartHomeApplication).appContainer
        setContent {
            SmartHomeApp(
                appContainer = container,
                pendingAlertDeviceId = pendingAlertDeviceId,
                onConsumePendingAlertDeviceId = { pendingAlertDeviceId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractAlertDeviceId(intent)
    }

    private fun extractAlertDeviceId(intent: Intent?) {
        val deviceId = (
            intent?.getStringExtra(IntrusionNotificationHelper.EXTRA_ALERT_DEVICE_ID)
                ?: intent?.getStringExtra("device_id")
            )?.trim()?.takeIf { it.isNotEmpty() }
        if (deviceId != null) {
            pendingAlertDeviceId = deviceId
            intent?.removeExtra(IntrusionNotificationHelper.EXTRA_ALERT_DEVICE_ID)
            intent?.removeExtra("device_id")
        }
    }
}
