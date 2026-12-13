package vn.edu.hust.smarthome.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.ui.graphics.vector.ImageVector
import vn.edu.hust.smarthome.R

object SmartHomeRoutes {
    const val DASHBOARD = "dashboard"
    const val HOMES_ROOMS = "homes_rooms"
    const val DEVICES_BASE = "devices"
    const val DEVICES_PATTERN = "devices?roomId={roomId}"
    const val PROFILE = "profile"
    const val DEVICE_DETAIL_BASE = "device_detail"
    const val DEVICE_DETAIL_PATTERN = "device_detail/{deviceId}"

    const val ARG_ROOM_ID = "roomId"
    const val ARG_DEVICE_ID = "deviceId"
    const val UNFILTERED_ROOM_ID = -1L

    fun devicesRoute(roomId: Long? = null): String {
        val encodedRoom = roomId ?: UNFILTERED_ROOM_ID
        return "$DEVICES_BASE?$ARG_ROOM_ID=$encodedRoom"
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
        routePattern = SmartHomeRoutes.HOMES_ROOMS,
        navigateRoute = SmartHomeRoutes.HOMES_ROOMS,
        labelRes = R.string.ui_nav_homes,
        icon = Icons.Default.Apartment
    ),
    TopLevelDestination(
        routePattern = SmartHomeRoutes.DEVICES_PATTERN,
        navigateRoute = SmartHomeRoutes.devicesRoute(null),
        labelRes = R.string.ui_nav_devices,
        icon = Icons.Default.Sensors
    ),
    TopLevelDestination(
        routePattern = SmartHomeRoutes.PROFILE,
        navigateRoute = SmartHomeRoutes.PROFILE,
        labelRes = R.string.ui_nav_profile,
        icon = Icons.Default.Person
    )
)
