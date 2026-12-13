package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput

interface DeviceRepository {
    suspend fun getDevices(filter: DeviceQueryFilter): NetworkResult<PagedResult<SmartDevice>>
    suspend fun getDeviceDetail(deviceId: String): NetworkResult<SmartDevice>
    suspend fun createDevice(input: CreateDeviceInput): NetworkResult<SmartDevice>
    suspend fun updateDevice(deviceId: String, input: UpdateDeviceInput): NetworkResult<SmartDevice>
    suspend fun patchDevice(deviceId: String, input: PatchDeviceInput): NetworkResult<SmartDevice>
    suspend fun deleteDevice(deviceId: String): NetworkResult<Unit>
    fun observeSessionSamples(deviceId: String): StateFlow<List<TelemetrySamplePoint>>
    fun clearSessionSamples() {}
}
