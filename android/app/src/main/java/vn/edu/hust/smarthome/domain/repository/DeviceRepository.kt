package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ControlCommandReceipt
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.HomeAutomationDraft
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.ProvisionChallenge
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RealtimeFeedEvent
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput

interface DeviceRepository {
    val demoSimulationEnabled: StateFlow<Boolean>
    val realtimeFeedEvents: StateFlow<List<RealtimeFeedEvent>>
    val homeAutomationState: StateFlow<HomeAutomationDraft>

    suspend fun getDevices(filter: DeviceQueryFilter): NetworkResult<PagedResult<SmartDevice>>
    suspend fun getDeviceDetail(deviceId: String): NetworkResult<SmartDevice>
    suspend fun createDevice(input: CreateDeviceInput): NetworkResult<SmartDevice>
    suspend fun updateDevice(deviceId: String, input: UpdateDeviceInput): NetworkResult<SmartDevice>
    suspend fun patchDevice(deviceId: String, input: PatchDeviceInput): NetworkResult<SmartDevice>
    suspend fun deleteDevice(deviceId: String): NetworkResult<Unit>
    suspend fun requestProvisionChallenge(homeId: Long, serialNumber: String): NetworkResult<ProvisionChallenge>
    suspend fun registerDeviceX509(homeId: Long, input: RegisterX509DeviceInput): NetworkResult<ProvisionedDeviceCredentials>
    suspend fun rotateDeviceToken(deviceId: String): NetworkResult<RotatedDeviceToken>
    fun observeSessionSamples(deviceId: String): StateFlow<List<TelemetrySamplePoint>>
    fun clearSessionSamples() {}

    fun setDemoSimulationEnabled(enabled: Boolean)
    fun emitDemoTelemetryTick(devices: List<SmartDevice>)
    fun effectiveDevice(device: SmartDevice): SmartDevice
    fun effectiveDevices(devices: List<SmartDevice>): List<SmartDevice>
    suspend fun executeControlCommand(
        device: SmartDevice,
        command: DeviceControlCommand
    ): NetworkResult<ControlCommandReceipt>
}
