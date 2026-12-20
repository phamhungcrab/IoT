package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState

interface RealtimeRepository {
    val connectionState: StateFlow<RealtimeConnectionState>
    val lastErrorMessage: StateFlow<String?>
    val telemetryEvents: SharedFlow<LiveTelemetryEvent>
    val lifecycleEvents: SharedFlow<LiveLifecycleEvent>
    val alertEvents: SharedFlow<LiveSecurityAlertEvent>

    fun observeHome(homeId: Long): Flow<Unit>
    fun observeDevice(homeId: Long, deviceId: String): Flow<Unit>
    fun disconnect()
}
