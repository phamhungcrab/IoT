package vn.edu.hust.smarthome.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SmartHomeSemanticColors(
    val online: Color,
    val onlineContainer: Color,
    val onOnlineContainer: Color,
    val offline: Color,
    val offlineContainer: Color,
    val onOfflineContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val alert: Color,
    val alertContainer: Color,
    val onAlertContainer: Color,
    val chartTemp: Color,
    val chartHumidity: Color,
    val chartLight: Color
)

val LightSemanticColors = SmartHomeSemanticColors(
    online = Color(0xFF146C3B),
    onlineContainer = Color(0xFFD3F5DF),
    onOnlineContainer = Color(0xFF05210F),
    offline = Color(0xFF4F5D64),
    offlineContainer = Color(0xFFDDE3E7),
    onOfflineContainer = Color(0xFF192226),
    warning = Color(0xFF8A5100),
    warningContainer = Color(0xFFFFDDB7),
    onWarningContainer = Color(0xFF2C1600),
    alert = Color(0xFFBA1A1A),
    alertContainer = Color(0xFFFFDAD6),
    onAlertContainer = Color(0xFF410002),
    chartTemp = Color(0xFFD84315),
    chartHumidity = Color(0xFF0277BD),
    chartLight = Color(0xFFEF6C00)
)

val DarkSemanticColors = SmartHomeSemanticColors(
    online = Color(0xFF6DD58C),
    onlineContainer = Color(0xFF0F522B),
    onOnlineContainer = Color(0xFFC4F3D3),
    offline = Color(0xFF9BA7AF),
    offlineContainer = Color(0xFF2B353A),
    onOfflineContainer = Color(0xFFD9E1E6),
    warning = Color(0xFFFFB95C),
    warningContainer = Color(0xFF683D00),
    onWarningContainer = Color(0xFFFFDDB7),
    alert = Color(0xFFFFB4AB),
    alertContainer = Color(0xFF93000A),
    onAlertContainer = Color(0xFFFFDAD6),
    chartTemp = Color(0xFFFF8A65),
    chartHumidity = Color(0xFF4FC3F7),
    chartLight = Color(0xFFFFB74D)
)

val LocalSmartHomeColors = staticCompositionLocalOf { LightSemanticColors }
