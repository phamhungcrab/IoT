package vn.edu.hust.smarthome.core.alert

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import vn.edu.hust.smarthome.SmartHomeApplication

/**
 * Receives Firebase Cloud Messaging token refreshes and push alert payloads from Backend
 * `FirebaseFcmPushClient`.
 *
 * - When the app is in background / swiped closed, Android OS automatically posts the `notification`
 *   payload onto our pre-created `smarthome_security_critical` / `smarthome_security_alerts` channel.
 * - When the app is in foreground (or receives a data-only push), [onMessageReceived] parses the
 *   payload and routes it through [IntrusionAlertCoordinator] with cross-channel deduplication.
 */
class SmartHomeFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed (len=${token.length})")
        val app = applicationContext as? SmartHomeApplication ?: return
        app.appContainer.intrusionAlertCoordinator.onFcmTokenRefreshed(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val parsed = FcmAlertPayloadParser.parse(
            data = message.data,
            notificationTitle = message.notification?.title,
            notificationBody = message.notification?.body
        ) ?: return

        val app = applicationContext as? SmartHomeApplication ?: return
        app.appContainer.intrusionAlertCoordinator.onFcmAlertReceived(parsed)
    }

    private companion object {
        const val TAG = "SmartHomeFcmSvc"
    }
}
