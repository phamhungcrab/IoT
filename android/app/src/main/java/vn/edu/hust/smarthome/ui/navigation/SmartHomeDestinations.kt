package vn.edu.hust.smarthome.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.ui.graphics.vector.ImageVector
import vn.edu.hust.smarthome.R

object SmartHomeRoutes {
    const val DASHBOARD = "dashboard"
    const val DEVICES_BASE = "devices"
    const val DEVICES_PATTERN = "devices?roomId={roomId}"
    const val REALTIME = "realtime"
    const val REALTIME_PATTERN = "realtime?deviceId={deviceId}"
    const val PROFILE = "profile"
    const val HOMES_ROOMS = "homes_rooms"
    const val DEVICE_DETAIL_BASE = "device_detail"
    const val DEVICE_DETAIL_PATTERN = "device_detail/{deviceId}"

    const val ARG_ROOM_ID = "roomId"
    const val ARG_DEVICE_ID = "deviceId"
    const val UNFILTERED_ROOM_ID = -1L

    fun devicesRoute(roomId: Long? = null): String {
        val encodedRoom = roomId ?: UNFILTERED_ROOM_ID
        return "$DEVICES_BASE?$ARG_ROOM_ID=$encodedRoom"
    }

    fun realtimeRoute(deviceId: String? = null): String {
        return if (deviceId.isNullOrBlank()) {
            REALTIME
        } else {
            "$REALTIME?$ARG_DEVICE_ID=${Uri.encode(deviceId)}"
        }
    }

    fun deviceDetailRoute(deviceId: String): String {
        return "$DEVICE_DETAIL_BASE/${Uri.encode(deviceId)}"
    }
}

data class TopLevelDestination(
    val routePattern: String,
    val navigateRoute: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
)

val SmartHomeTopLevelDestinations = listOf(
    TopLevelDestination(
        routePattern = SmartHomeRoutes.DASHBOARD,
        navigateRoute = SmartHomeRoutes.DASHBOARD,
        labelRes = R.string.ui_nav_dashboard,
        icon = Icons.Default.Dashboard
    ),
    TopLevelDestination(
        routePattern = SmartHomeRoutes.DEVICES_PATTERN,
        navigateRoute = SmartHomeRoutes.devicesRoute(null),
        labelRes = R.string.ui_nav_devices,
        icon = Icons.Default.Sensors
    ),
    TopLevelDestination(
        routePattern = SmartHomeRoutes.REALTIME_PATTERN,
        navigateRoute = SmartHomeRoutes.realtimeRoute(null),
        labelRes = R.string.ui_nav_realtime,
        icon = Icons.Default.ShowChart
    ),
    TopLevelDestination(
        routePattern = SmartHomeRoutes.PROFILE,
        navigateRoute = SmartHomeRoutes.PROFILE,
        labelRes = R.string.ui_nav_profile,
        icon = Icons.Default.Person
    )
)
