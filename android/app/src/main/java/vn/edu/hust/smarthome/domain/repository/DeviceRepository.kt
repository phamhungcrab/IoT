package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ControlCommandReceipt
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DeviceAttributes
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceLatestTelemetry
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.HomeAutomationDraft
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.ProvisionChallenge
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RealtimeFeedEvent
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetryAttributeScope
import vn.edu.hust.smarthome.domain.model.TelemetryHistoryAgg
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
    suspend fun getTelemetryHistory(
        deviceId: String,
        keys: String? = null,
        startTsIso: String,
        endTsIso: String,
        intervalMs: Long? = null,
        agg: TelemetryHistoryAgg = TelemetryHistoryAgg.NONE,
        limit: Int? = null
    ): NetworkResult<DeviceTelemetryHistory>
    suspend fun getLatestTelemetry(
        deviceId: String,
        keys: String? = null,
        refresh: Boolean = false
    ): NetworkResult<DeviceLatestTelemetry>
    suspend fun getDeviceAttributes(
        deviceId: String,
        scope: TelemetryAttributeScope = TelemetryAttributeScope.CLIENT_SCOPE,
        keys: String? = null
    ): NetworkResult<DeviceScopeAttributes>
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

    /** `GET /devices/rpc/support` — returns [NetworkResult.Error] with NotFound when no manifest exists. */
    suspend fun getRpcSupport(deviceId: String): NetworkResult<vn.edu.hust.smarthome.domain.model.DeviceRpcSupport> =
        NetworkResult.Error(
            vn.edu.hust.smarthome.core.result.AppError.NotFound("Chưa hỗ trợ điều khiển"),
            canRetry = false
        )

    /** `POST /devices/rpc/command` — params are coerced to `params_schema` types before sending. */
    suspend fun sendRpcCommand(
        deviceId: String,
        method: String,
        params: Map<String, Any?>,
        methodSpec: vn.edu.hust.smarthome.domain.model.RpcMethodSpec?
    ): NetworkResult<vn.edu.hust.smarthome.domain.model.RpcCommandResult> =
        NetworkResult.Error(
            vn.edu.hust.smarthome.core.result.AppError.NotFound("Chưa hỗ trợ điều khiển"),
            canRetry = false
        )
}
