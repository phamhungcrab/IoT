package vn.edu.hust.smarthome.data.repository

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper
import vn.edu.hust.smarthome.data.remote.mapper.parseIsoInstantOrNull
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.data.remote.mapper.toRequestDto
import vn.edu.hust.smarthome.data.remote.mapper.toWireQueryOrNull
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

class DeviceRepositoryImpl(
    private val deviceApi: SmartHomeDeviceApi,
    private val onUnauthorizedSession: ((String) -> Unit)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DeviceRepository {

    private val sessionSamplesByDevice = ConcurrentHashMap<String, MutableStateFlow<List<TelemetrySamplePoint>>>()

    override suspend fun getDevices(
        filter: DeviceQueryFilter
    ): NetworkResult<PagedResult<SmartDevice>> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.listDevices(
                    homeId = filter.homeId,
                    roomId = filter.roomId,
                    deviceType = filter.deviceType?.toWireQueryOrNull(),
                    connectionStatus = filter.connectionStatus?.toWireQueryOrNull(),
                    keyword = filter.keyword?.trim()?.takeIf { it.isNotEmpty() },
                    page = filter.page.coerceAtLeast(0),
                    size = filter.size.coerceIn(1, 100),
                    sort = filter.sort.trim().takeIf { it.isNotEmpty() }
                )
            },
            mapper = { pageDto ->
                val now = Instant.now()
                val paged = pageDto.toDomain { dto -> dto.toDomain(now = now) }
                paged.items.forEach(::recordSessionTelemetrySample)
                paged
            }
        )
    }

    override suspend fun getDeviceDetail(deviceId: String): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.getDevice(deviceId = deviceId) },
            mapper = { dto ->
                dto.toDomain(now = Instant.now()).also(::recordSessionTelemetrySample)
            }
        )
    }

    override suspend fun createDevice(input: CreateDeviceInput): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.createDevice(input.toRequestDto()) },
            mapper = { dto ->
                dto.toDomain(now = Instant.now()).also(::recordSessionTelemetrySample)
            }
        )
    }

    override suspend fun updateDevice(
        deviceId: String,
        input: UpdateDeviceInput
    ): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.updateDevice(deviceId = deviceId, request = input.toRequestDto()) },
            mapper = { dto ->
                dto.toDomain(now = Instant.now()).also(::recordSessionTelemetrySample)
            }
        )
    }

    override suspend fun patchDevice(
        deviceId: String,
        input: PatchDeviceInput
    ): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.patchDevice(deviceId = deviceId, request = input.toRequestDto()) },
            mapper = { dto ->
                dto.toDomain(now = Instant.now()).also(::recordSessionTelemetrySample)
            }
        )
    }

    override suspend fun deleteDevice(deviceId: String): NetworkResult<Unit> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeVoidWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.deleteDevice(deviceId = deviceId) }
        )
        if (result is NetworkResult.Success) {
            sessionSamplesByDevice.remove(deviceId)
        }
        result
    }

    override fun observeSessionSamples(deviceId: String): StateFlow<List<TelemetrySamplePoint>> =
        getOrCreateSampleFlow(deviceId).asStateFlow()

    override fun clearSessionSamples() {
        sessionSamplesByDevice.values.forEach { flow ->
            synchronized(flow) {
                flow.value = emptyList()
            }
        }
        sessionSamplesByDevice.clear()
    }

    private fun getOrCreateSampleFlow(deviceId: String): MutableStateFlow<List<TelemetrySamplePoint>> =
        sessionSamplesByDevice.computeIfAbsent(deviceId) { MutableStateFlow(emptyList()) }

    private fun recordSessionTelemetrySample(device: SmartDevice) {
        val env = device.environmentTelemetry ?: return
        val lightValue = env.lightLux ?: env.lightRaw?.toDouble()
        if (env.temperatureC == null && env.humidityPct == null && lightValue == null) {
            return
        }

        val parsedTs = parseIsoInstantOrNull(device.lastTelemetryTs)
        val nowEpochMs = System.currentTimeMillis()
        val pointEpochMs = parsedTs?.toEpochMilli() ?: nowEpochMs
        val flow = getOrCreateSampleFlow(device.id)

        synchronized(flow) {
            val current = flow.value
            val last = current.lastOrNull()
            // Avoid duplicate points when backend returns the exact same telemetry timestamp & values
            if (last != null &&
                last.timestampEpochMs == pointEpochMs &&
                last.temperatureC == env.temperatureC &&
                last.humidityPct == env.humidityPct &&
                last.lightValue == lightValue
            ) {
                return
            }

            val effectiveEpochMs = if (last != null && pointEpochMs <= last.timestampEpochMs) {
                nowEpochMs.coerceAtLeast(last.timestampEpochMs + 1L)
            } else {
                pointEpochMs
            }

            val label = TIME_LABEL_FORMATTER.format(Instant.ofEpochMilli(effectiveEpochMs))
            val point = TelemetrySamplePoint(
                timestampEpochMs = effectiveEpochMs,
                label = label,
                temperatureC = env.temperatureC,
                humidityPct = env.humidityPct,
                lightValue = lightValue
            )

            flow.value = (current + point).takeLast(MAX_SESSION_SAMPLES)
        }
    }

    companion object {
        private const val MAX_SESSION_SAMPLES = 40
        private val VIETNAM_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
        private val TIME_LABEL_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(VIETNAM_ZONE)
    }
}
