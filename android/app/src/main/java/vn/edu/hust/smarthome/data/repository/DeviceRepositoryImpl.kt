package vn.edu.hust.smarthome.data.repository

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.dto.ProvisionChallengeRequestDto
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper
import vn.edu.hust.smarthome.data.remote.mapper.buildRpcParamsJson
import vn.edu.hust.smarthome.data.remote.mapper.parseIsoInstantOrNull
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.data.remote.mapper.toDomainOrNull
import vn.edu.hust.smarthome.data.remote.mapper.toRequestDto
import vn.edu.hust.smarthome.data.remote.mapper.toWireQueryOrNull
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.ControlCommandReceipt
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceLatestTelemetry
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.HomeAutomationDraft
import vn.edu.hust.smarthome.domain.model.PagedResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.ProvisionChallenge
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RealtimeEventCategory
import vn.edu.hust.smarthome.domain.model.RealtimeFeedEvent
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetryAttributeScope
import vn.edu.hust.smarthome.domain.model.TelemetryHistoryAgg
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

class DeviceRepositoryImpl(
    private val deviceApi: SmartHomeDeviceApi,
    private val onUnauthorizedSession: ((String) -> Unit)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DeviceRepository {

    private data class DeviceOverlay(
        val temperatureC: Double? = null,
        val humidityPct: Double? = null,
        val ambientLux: Double? = null,
        val lampOn: Boolean? = null,
        val fanOn: Boolean? = null,
        val envMode: String? = null,
        val securityMode: String? = null,
        val motionDetected: Boolean? = null,
        val alarmOn: Boolean? = null,
        val servoAngle: Int? = null,
        val eventType: String? = null,
        val triggerSource: String? = null,
        val lastUpdatedEpochMs: Long = System.currentTimeMillis()
    ) {
        val effectiveLightLux: Double?
            get() = ambientLux?.let { amb ->
                round1((amb + if (lampOn == true) LAMP_LUX_BOOST else 0.0).coerceIn(30.0, 420.0))
            }
    }

    private val engineLock = Any()
    private val rawDevicesById = ConcurrentHashMap<String, SmartDevice>()
    private val overlaysByDevice = ConcurrentHashMap<String, DeviceOverlay>()
    private val sessionSamplesByDevice = ConcurrentHashMap<String, MutableStateFlow<List<TelemetrySamplePoint>>>()

    private val eventIdSeq = AtomicLong(1L)
    private val tickSeq = AtomicLong(0L)

    private val _demoSimulationEnabled = MutableStateFlow(false)
    override val demoSimulationEnabled: StateFlow<Boolean> = _demoSimulationEnabled.asStateFlow()

    private val _realtimeFeedEvents = MutableStateFlow<List<RealtimeFeedEvent>>(emptyList())
    override val realtimeFeedEvents: StateFlow<List<RealtimeFeedEvent>> = _realtimeFeedEvents.asStateFlow()

    private val _homeAutomationState = MutableStateFlow(HomeAutomationDraft())
    override val homeAutomationState: StateFlow<HomeAutomationDraft> = _homeAutomationState.asStateFlow()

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
                val rawPaged = pageDto.toDomain { dto -> dto.toDomain(now = now) }
                val transformedItems = rawPaged.items.map(::ingestRawServerDevice)
                rawPaged.copy(items = transformedItems)
            }
        )
    }

    override suspend fun getDeviceDetail(deviceId: String): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.getDevice(deviceId = deviceId) },
            mapper = { dto ->
                ingestRawServerDevice(dto.toDomain(now = Instant.now()))
            }
        )
    }

    override suspend fun createDevice(input: CreateDeviceInput): NetworkResult<SmartDevice> = withContext(ioDispatcher) {
        NetworkResult.Error(
            error = AppError.ValidationError(
                userMessage = "Vui lòng thêm thiết bị qua quy trình xác thực hai bước mới trên hệ thống."
            ),
            canRetry = false
        )
    }

    override suspend fun requestProvisionChallenge(
        homeId: Long,
        serialNumber: String
    ): NetworkResult<ProvisionChallenge> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.requestProvisionChallenge(
                    homeId = homeId,
                    request = ProvisionChallengeRequestDto(serialNumber = serialNumber.trim())
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun registerDeviceX509(
        homeId: Long,
        input: RegisterX509DeviceInput
    ): NetworkResult<ProvisionedDeviceCredentials> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.registerDeviceX509(
                    homeId = homeId,
                    request = input.toRequestDto()
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun rotateDeviceToken(deviceId: String): NetworkResult<RotatedDeviceToken> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.rotateDeviceToken(deviceId = deviceId) },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getTelemetryHistory(
        deviceId: String,
        keys: String?,
        startTsIso: String,
        endTsIso: String,
        intervalMs: Long?,
        agg: TelemetryHistoryAgg,
        limit: Int?
    ): NetworkResult<DeviceTelemetryHistory> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.getTelemetryHistory(
                    deviceId = deviceId,
                    keys = keys?.trim()?.takeIf { it.isNotEmpty() },
                    startTs = startTsIso,
                    endTs = endTsIso,
                    intervalMs = intervalMs?.takeIf { agg != TelemetryHistoryAgg.NONE },
                    agg = agg.wireValue,
                    limit = limit?.coerceIn(1, 1000)?.takeIf { agg == TelemetryHistoryAgg.NONE }
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getLatestTelemetry(
        deviceId: String,
        keys: String?,
        refresh: Boolean
    ): NetworkResult<DeviceLatestTelemetry> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.getLatestTelemetry(
                    deviceId = deviceId,
                    keys = keys?.trim()?.takeIf { it.isNotEmpty() },
                    refresh = refresh
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getRpcSupport(
        deviceId: String
    ): NetworkResult<vn.edu.hust.smarthome.domain.model.DeviceRpcSupport> = withContext(ioDispatcher) {
        when (
            val res = ApiErrorMapper.executeWrapped(
                onUnauthorizedSession = onUnauthorizedSession,
                call = { deviceApi.getRpcSupport(deviceId = deviceId) },
                mapper = { it.toDomainOrNull() }
            )
        ) {
            is NetworkResult.Success -> res.data?.let { NetworkResult.Success(it) }
                ?: NetworkResult.Error(
                    vn.edu.hust.smarthome.core.result.AppError.NotFound(
                        "Máy chủ chưa có cấu hình điều khiển (rpc-manifest) cho thiết bị này."
                    ),
                    canRetry = false
                )
            is NetworkResult.Error -> res
        }
    }

    override suspend fun sendRpcCommand(
        deviceId: String,
        method: String,
        params: Map<String, Any?>,
        methodSpec: vn.edu.hust.smarthome.domain.model.RpcMethodSpec?
    ): NetworkResult<vn.edu.hust.smarthome.domain.model.RpcCommandResult> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.sendRpcCommand(
                    vn.edu.hust.smarthome.data.remote.dto.RpcCommandRequestDto(
                        deviceId = deviceId,
                        method = method,
                        params = buildRpcParamsJson(methodSpec, params)
                    )
                )
            },
            mapper = { it.toDomain() }
        )
    }

    override suspend fun getDeviceAttributes(
        deviceId: String,
        scope: TelemetryAttributeScope,
        keys: String?
    ): NetworkResult<DeviceScopeAttributes> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = {
                deviceApi.getDeviceAttributes(
                    deviceId = deviceId,
                    scope = scope.wireValue,
                    keys = keys?.trim()?.takeIf { it.isNotEmpty() }
                )
            },
            mapper = { it.toDomain() }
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
                ingestRawServerDevice(dto.toDomain(now = Instant.now()))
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
                ingestRawServerDevice(dto.toDomain(now = Instant.now()))
            }
        )
    }

    override suspend fun deleteDevice(deviceId: String): NetworkResult<Unit> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeVoidWrapped(
            onUnauthorizedSession = onUnauthorizedSession,
            call = { deviceApi.deleteDevice(deviceId = deviceId) }
        )
        if (result is NetworkResult.Success) {
            synchronized(engineLock) {
                rawDevicesById.remove(deviceId)
                overlaysByDevice.remove(deviceId)
                sessionSamplesByDevice.remove(deviceId)
            }
        }
        result
    }

    override fun observeSessionSamples(deviceId: String): StateFlow<List<TelemetrySamplePoint>> =
        getOrCreateSampleFlow(deviceId).asStateFlow()

    override fun clearSessionSamples() {
        synchronized(engineLock) {
            sessionSamplesByDevice.values.forEach { flow ->
                synchronized(flow) {
                    flow.value = emptyList()
                }
            }
            sessionSamplesByDevice.clear()
            overlaysByDevice.clear()
            rawDevicesById.clear()
            _realtimeFeedEvents.value = emptyList()
            _homeAutomationState.value = HomeAutomationDraft()
            _demoSimulationEnabled.value = false
        }
    }

    override fun setDemoSimulationEnabled(enabled: Boolean) {
        synchronized(engineLock) {
            if (_demoSimulationEnabled.value == enabled) return
            _demoSimulationEnabled.value = enabled

            if (!enabled) {
                // Restore strictly authentic server state & clear synthetic preview state
                overlaysByDevice.clear()
                _realtimeFeedEvents.value = _realtimeFeedEvents.value.filter { !it.isSimulated }
                for ((deviceId, flow) in sessionSamplesByDevice.entries) {
                    synchronized(flow) {
                        flow.value = emptyList()
                    }
                    rawDevicesById[deviceId]?.let { raw ->
                        if (raw.hasRealNumericEnvironmentTelemetry()) {
                            recordSessionTelemetrySample(raw)
                        }
                    }
                }
            } else {
                rawDevicesById.values.forEach { raw ->
                    val overlay = getOrInitOverlayLocked(raw)
                    if (!raw.hasRealNumericEnvironmentTelemetry()) {
                        seedInitialDemoSamplesIfNeededLocked(raw, overlay)
                    }
                }
            }
        }
    }

    override fun effectiveDevice(device: SmartDevice): SmartDevice = synchronized(engineLock) {
        val rawBase = rawDevicesById[device.id]?.copy(
            name = device.name,
            roomId = device.roomId,
            roomName = device.roomName
        ) ?: device.also { rawDevicesById[device.id] = it }

        if (!_demoSimulationEnabled.value) {
            return@synchronized rawBase
        }

        val overlay = getOrInitOverlayLocked(rawBase)
        if (!rawBase.hasRealNumericEnvironmentTelemetry()) {
            seedInitialDemoSamplesIfNeededLocked(rawBase, overlay)
        }
        applyOverlayLocked(rawBase, overlay)
    }

    override fun effectiveDevices(devices: List<SmartDevice>): List<SmartDevice> =
        devices.map(::effectiveDevice)

    override fun emitDemoTelemetryTick(devices: List<SmartDevice>) {
        if (!_demoSimulationEnabled.value || devices.isEmpty()) return

        synchronized(engineLock) {
            if (!_demoSimulationEnabled.value) return
            val tick = tickSeq.incrementAndGet()
            val nowMs = System.currentTimeMillis()
            val thresholds = _homeAutomationState.value

            for (incoming in devices) {
                val rawBase = rawDevicesById[incoming.id]?.copy(
                    name = incoming.name,
                    roomId = incoming.roomId,
                    roomName = incoming.roomName
                ) ?: incoming.also { rawDevicesById[incoming.id] = it }

                val current = getOrInitOverlayLocked(rawBase)
                seedInitialDemoSamplesIfNeededLocked(rawBase, current)

                when (rawBase.deviceType) {
                    DeviceType.ENVIRONMENT -> {
                        val phaseOffset = (rawBase.id.hashCode() and 7) * 0.65
                        val wave = sin(tick * 0.55 + phaseOffset)
                        val fanOnPrev = current.fanOn ?: false
                        val lampOnPrev = current.lampOn ?: false
                        val mode = current.envMode ?: thresholds.envMode

                        val prevTemp = current.temperatureC ?: 29.1
                        val coolingDrift = if (fanOnPrev) -0.14 else 0.09
                        val nextTemp = round1((prevTemp + coolingDrift + wave * 0.07).coerceIn(27.8, 30.6))

                        val prevHum = current.humidityPct ?: 64.2
                        val humDrift = (if (fanOnPrev) -0.12 else 0.08) - (nextTemp - prevTemp) * 0.35 + cos(tick * 0.4 + phaseOffset) * 0.12
                        val nextHum = round1((prevHum + humDrift).coerceIn(61.0, 68.0))

                        val prevAmbient = current.ambientLux ?: 132.0
                        val nextAmbient = round1((prevAmbient + cos(tick * 0.5 + phaseOffset) * 6.0).coerceIn(95.0, 235.0))

                        var nextFan = fanOnPrev
                        var nextLamp = lampOnPrev
                        if (mode.equals("AUTO", ignoreCase = true)) {
                            nextFan = when {
                                nextTemp >= thresholds.tempHighC -> true
                                nextTemp <= thresholds.tempLowC -> false
                                else -> fanOnPrev
                            }
                            nextLamp = when {
                                nextAmbient <= thresholds.lightLowLux -> true
                                nextAmbient >= thresholds.lightHighLux -> false
                                else -> lampOnPrev
                            }
                            if (nextFan != fanOnPrev) {
                                prependFeedEventLocked(
                                    device = rawBase,
                                    category = RealtimeEventCategory.CONTROL,
                                    message = if (nextFan) {
                                        "Tự động bật quạt thông gió (${nextTemp}°C)"
                                    } else {
                                        "Tự động tắt quạt thông gió (${nextTemp}°C)"
                                    },
                                    timestampMs = nowMs,
                                    isSimulated = true
                                )
                            }
                            if (nextLamp != lampOnPrev) {
                                prependFeedEventLocked(
                                    device = rawBase,
                                    category = RealtimeEventCategory.CONTROL,
                                    message = if (nextLamp) {
                                        "Tự động bật đèn khi ánh sáng yếu"
                                    } else {
                                        "Tự động tắt đèn khi đủ sáng"
                                    },
                                    timestampMs = nowMs,
                                    isSimulated = true
                                )
                            }
                        }

                        val nextOverlay = current.copy(
                            temperatureC = nextTemp,
                            humidityPct = nextHum,
                            ambientLux = nextAmbient,
                            fanOn = nextFan,
                            lampOn = nextLamp,
                            envMode = mode,
                            lastUpdatedEpochMs = nowMs
                        )
                        overlaysByDevice[rawBase.id] = nextOverlay

                        val overlaid = applyOverlayLocked(rawBase, nextOverlay)
                        appendTelemetryPointDirect(
                            deviceId = rawBase.id,
                            epochMs = nowMs,
                            temperatureC = nextOverlay.temperatureC,
                            humidityPct = nextOverlay.humidityPct,
                            lightValue = nextOverlay.effectiveLightLux
                        )

                        if (tick % 2L == 1L || _realtimeFeedEvents.value.isEmpty()) {
                            val luxInt = nextOverlay.effectiveLightLux?.roundToInt() ?: 0
                            prependFeedEventLocked(
                                device = overlaid,
                                category = RealtimeEventCategory.TELEMETRY,
                                message = "Nhiệt độ ${nextTemp}°C • Độ ẩm ${nextHum}% • Ánh sáng $luxInt lux",
                                timestampMs = nowMs,
                                isSimulated = true
                            )
                        }
                    }

                    DeviceType.SECURITY -> {
                        val nextOverlay = current.copy(lastUpdatedEpochMs = nowMs)
                        overlaysByDevice[rawBase.id] = nextOverlay
                        if (tick % 4L == 1L) {
                            val secModeLabel = if (nextOverlay.securityMode.equals("AWAY", true)) "Vắng nhà" else "Ở nhà"
                            val angle = nextOverlay.servoAngle ?: 0
                            val doorLabel = if (angle <= 5) "Cửa đang đóng" else "Cửa mở $angle°"
                            prependFeedEventLocked(
                                device = rawBase,
                                category = RealtimeEventCategory.SECURITY,
                                message = "$doorLabel • Chế độ $secModeLabel",
                                timestampMs = nowMs,
                                isSimulated = true
                            )
                        }
                    }

                    DeviceType.OTHER,
                    DeviceType.UNKNOWN -> Unit
                }
            }
        }
    }

    override suspend fun executeControlCommand(
        device: SmartDevice,
        command: DeviceControlCommand
    ): NetworkResult<ControlCommandReceipt> = withContext(ioDispatcher) {
        synchronized(engineLock) {
            if (!_demoSimulationEnabled.value) {
                return@synchronized NetworkResult.Error(
                    error = AppError.ValidationError(
                        userMessage = "Tính năng gửi lệnh điều khiển đang chờ máy chủ mở kết nối ThingsBoard."
                    ),
                    canRetry = false
                )
            }
            val nowMs = System.currentTimeMillis()
            val rawBase = rawDevicesById[device.id]?.copy(
                name = device.name,
                roomId = device.roomId,
                roomName = device.roomName
            ) ?: device.also { rawDevicesById[device.id] = it }

            val current = getOrInitOverlayLocked(rawBase)
            var feedCategory = RealtimeEventCategory.CONTROL
            var feedMessage = command.summaryLabel

            val updatedOverlay = when (command) {
                is DeviceControlCommand.SetEnvironmentMode -> {
                    val normalizedMode = if (command.mode.equals("AUTO", ignoreCase = true)) "AUTO" else "MANUAL"
                    val thresholds = _homeAutomationState.value.copy(envMode = normalizedMode)
                    _homeAutomationState.value = thresholds

                    var nextFan = current.fanOn ?: false
                    var nextLamp = current.lampOn ?: false
                    if (normalizedMode == "AUTO") {
                        val temp = current.temperatureC ?: 29.0
                        val amb = current.ambientLux ?: 130.0
                        if (temp >= thresholds.tempHighC) nextFan = true
                        else if (temp <= thresholds.tempLowC) nextFan = false
                        if (amb <= thresholds.lightLowLux) nextLamp = true
                        else if (amb >= thresholds.lightHighLux) nextLamp = false
                    }
                    current.copy(
                        envMode = normalizedMode,
                        fanOn = nextFan,
                        lampOn = nextLamp,
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetLamp -> {
                    // ESP32 firmware rule: manual lamp actuation switches device mode to MANUAL
                    val wasAuto = current.envMode.equals("AUTO", ignoreCase = true)
                    _homeAutomationState.value = _homeAutomationState.value.copy(envMode = "MANUAL")
                    if (wasAuto) {
                        feedMessage = "${command.summaryLabel} • Chuyển sang Thủ công"
                    }
                    current.copy(
                        lampOn = command.enabled,
                        envMode = "MANUAL",
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetFan -> {
                    // ESP32 firmware rule: manual fan actuation switches device mode to MANUAL
                    val wasAuto = current.envMode.equals("AUTO", ignoreCase = true)
                    _homeAutomationState.value = _homeAutomationState.value.copy(envMode = "MANUAL")
                    if (wasAuto) {
                        feedMessage = "${command.summaryLabel} • Chuyển sang Thủ công"
                    }
                    current.copy(
                        fanOn = command.enabled,
                        envMode = "MANUAL",
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetEnvironmentThresholds -> {
                    val clampedHighTemp = round1(command.tempHighC.coerceIn(22.0, 42.0))
                    val clampedLowTemp = round1((clampedHighTemp - 2.0).coerceAtLeast(18.0))
                    val clampedLowLux = round1(command.lightLowLux.coerceIn(20.0, 800.0))
                    val clampedHighLux = round1(clampedLowLux + 50.0)
                    val nextDraft = _homeAutomationState.value.copy(
                        tempHighC = clampedHighTemp,
                        tempLowC = clampedLowTemp,
                        lightLowLux = clampedLowLux,
                        lightHighLux = clampedHighLux
                    )
                    _homeAutomationState.value = nextDraft

                    var nextFan = current.fanOn ?: false
                    var nextLamp = current.lampOn ?: false
                    if (current.envMode.equals("AUTO", ignoreCase = true)) {
                        val temp = current.temperatureC ?: 29.0
                        val amb = current.ambientLux ?: 130.0
                        if (temp >= nextDraft.tempHighC) nextFan = true
                        else if (temp <= nextDraft.tempLowC) nextFan = false
                        if (amb <= nextDraft.lightLowLux) nextLamp = true
                        else if (amb >= nextDraft.lightHighLux) nextLamp = false
                    }
                    current.copy(
                        fanOn = nextFan,
                        lampOn = nextLamp,
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetSecurityMode -> {
                    feedCategory = RealtimeEventCategory.SECURITY
                    val normalizedSecMode = if (command.mode.equals("AWAY", ignoreCase = true)) "AWAY" else "HOME"
                    _homeAutomationState.value = _homeAutomationState.value.copy(securityMode = normalizedSecMode)
                    current.copy(
                        securityMode = normalizedSecMode,
                        motionDetected = if (normalizedSecMode == "HOME") false else (current.motionDetected ?: false),
                        eventType = "security_mode_changed",
                        triggerSource = "homeowner_app",
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetAlarm -> {
                    feedCategory = RealtimeEventCategory.SECURITY
                    current.copy(
                        alarmOn = command.enabled,
                        motionDetected = if (!command.enabled) false else (current.motionDetected ?: false),
                        eventType = if (command.enabled) "alarm_triggered" else "alarm_cleared",
                        triggerSource = "homeowner_app",
                        lastUpdatedEpochMs = nowMs
                    )
                }

                is DeviceControlCommand.SetDoorAngle -> {
                    val clampedAngle = command.angleDeg.coerceIn(0, 180)
                    current.copy(
                        servoAngle = clampedAngle,
                        eventType = "servo_moved",
                        triggerSource = "homeowner_app",
                        lastUpdatedEpochMs = nowMs
                    )
                }
            }

            overlaysByDevice[rawBase.id] = updatedOverlay

            if (_demoSimulationEnabled.value && rawBase.deviceType == DeviceType.ENVIRONMENT) {
                seedInitialDemoSamplesIfNeededLocked(rawBase, updatedOverlay)
                appendTelemetryPointDirect(
                    deviceId = rawBase.id,
                    epochMs = nowMs,
                    temperatureC = updatedOverlay.temperatureC,
                    humidityPct = updatedOverlay.humidityPct,
                    lightValue = updatedOverlay.effectiveLightLux
                )
            }

            prependFeedEventLocked(
                device = rawBase,
                category = feedCategory,
                message = feedMessage,
                timestampMs = nowMs,
                isSimulated = true
            )

            val friendlyName = rawBase.name.ifBlank { rawBase.id }
            NetworkResult.Success(
                ControlCommandReceipt(
                    deviceId = rawBase.id,
                    deviceName = friendlyName,
                    rpcMethod = command.rpcMethod,
                    summaryLabel = command.summaryLabel,
                    isSimulatedPreview = true,
                    timestampEpochMs = nowMs
                )
            )
        }
    }

    private fun ingestRawServerDevice(raw: SmartDevice): SmartDevice = synchronized(engineLock) {
        rawDevicesById[raw.id] = raw
        if (raw.hasRealNumericEnvironmentTelemetry()) {
            recordSessionTelemetrySample(raw)
        }
        if (!_demoSimulationEnabled.value) {
            return@synchronized raw
        }

        val overlay = getOrInitOverlayLocked(raw)
        if (raw.hasRealNumericEnvironmentTelemetry()) {
            // Keep overlay numeric readings synced to real server values when server actively publishes
            val rawEnv = raw.environmentTelemetry!!
            val realLamp = overlay.lampOn ?: rawEnv.lampOn ?: false
            val realLux = rawEnv.lightLux ?: rawEnv.lightRaw?.toDouble()
            val syncedAmbient = realLux?.let { lux ->
                (lux - if (realLamp) LAMP_LUX_BOOST else 0.0).coerceAtLeast(30.0)
            } ?: overlay.ambientLux
            val synced = overlay.copy(
                temperatureC = rawEnv.temperatureC ?: overlay.temperatureC,
                humidityPct = rawEnv.humidityPct ?: overlay.humidityPct,
                ambientLux = syncedAmbient
            )
            overlaysByDevice[raw.id] = synced
            return@synchronized applyOverlayLocked(raw, synced)
        } else {
            seedInitialDemoSamplesIfNeededLocked(raw, overlay)
            return@synchronized applyOverlayLocked(raw, overlay)
        }
    }

    private fun getOrInitOverlayLocked(raw: SmartDevice): DeviceOverlay {
        overlaysByDevice[raw.id]?.let { return it }

        val seedBias = (raw.id.hashCode() and 0x0F) * 0.08
        val draft = _homeAutomationState.value
        val rawEnv = raw.environmentTelemetry
        val rawSec = raw.securityTelemetry

        val initLamp = rawEnv?.lampOn ?: false
        val rawLux = rawEnv?.lightLux ?: rawEnv?.lightRaw?.toDouble()
        val initAmbientLux = rawLux?.let { (it - if (initLamp) LAMP_LUX_BOOST else 0.0).coerceAtLeast(40.0) }
            ?: round1(135.0 + (raw.id.hashCode() and 7) * 6.0)

        val created = DeviceOverlay(
            temperatureC = rawEnv?.temperatureC ?: round1((28.8 + (seedBias % 1.1)).coerceIn(28.0, 30.2)),
            humidityPct = rawEnv?.humidityPct ?: round1((64.0 + (seedBias % 2.5)).coerceIn(61.5, 67.5)),
            ambientLux = initAmbientLux,
            lampOn = initLamp,
            fanOn = rawEnv?.fanOn ?: false,
            envMode = rawEnv?.mode ?: draft.envMode,
            securityMode = rawSec?.securityMode ?: draft.securityMode,
            motionDetected = rawSec?.motionDetected ?: false,
            alarmOn = rawSec?.alarmOn ?: false,
            servoAngle = (rawSec?.servoAngle ?: 0).coerceIn(0, 180),
            eventType = rawSec?.eventType,
            triggerSource = rawSec?.triggerSource,
            lastUpdatedEpochMs = System.currentTimeMillis()
        )
        overlaysByDevice[raw.id] = created
        return created
    }

    private fun applyOverlayLocked(raw: SmartDevice, overlay: DeviceOverlay): SmartDevice {
        val updatedIso = Instant.ofEpochMilli(overlay.lastUpdatedEpochMs).toString()
        val rawEnv = raw.environmentTelemetry
        val rawSec = raw.securityTelemetry

        val effectiveEnv = if (raw.deviceType == DeviceType.ENVIRONMENT || rawEnv != null) {
            EnvironmentTelemetry(
                temperatureC = rawEnv?.temperatureC ?: overlay.temperatureC,
                humidityPct = rawEnv?.humidityPct ?: overlay.humidityPct,
                lightLux = rawEnv?.lightLux ?: overlay.effectiveLightLux,
                lightRaw = rawEnv?.lightRaw,
                lampOn = overlay.lampOn ?: rawEnv?.lampOn ?: false,
                fanOn = overlay.fanOn ?: rawEnv?.fanOn ?: false,
                mode = overlay.envMode ?: rawEnv?.mode ?: "AUTO",
                sensorHealth = rawEnv?.sensorHealth?.takeIf { it != SensorHealth.UNKNOWN && it != SensorHealth.FAULT }
                    ?: SensorHealth.OK,
                uptimeMs = rawEnv?.uptimeMs
            ).let { merged ->
                // During active demo ticks/controls on devices without live server stream, reflect evolved overlay readings
                if (!raw.hasRealNumericEnvironmentTelemetry()) {
                    merged.copy(
                        temperatureC = overlay.temperatureC,
                        humidityPct = overlay.humidityPct,
                        lightLux = overlay.effectiveLightLux
                    )
                } else {
                    merged
                }
            }
        } else {
            null
        }

        val effectiveSec = if (raw.deviceType == DeviceType.SECURITY || rawSec != null) {
            SecurityTelemetry(
                securityMode = overlay.securityMode ?: rawSec?.securityMode ?: "HOME",
                motionDetected = overlay.motionDetected ?: rawSec?.motionDetected ?: false,
                alarmOn = overlay.alarmOn ?: rawSec?.alarmOn ?: false,
                servoAngle = overlay.servoAngle ?: rawSec?.servoAngle ?: 0,
                eventType = overlay.eventType ?: rawSec?.eventType,
                triggerSource = overlay.triggerSource ?: rawSec?.triggerSource,
                uptimeMs = rawSec?.uptimeMs
            )
        } else {
            null
        }

        return raw.copy(
            connectionStatus = ConnectionStatus.ONLINE,
            environmentTelemetry = effectiveEnv,
            securityTelemetry = effectiveSec,
            lastTelemetryTs = raw.lastTelemetryTs ?: updatedIso,
            lastSeenAt = updatedIso,
            isTelemetryStale = false
        )
    }

    private fun seedInitialDemoSamplesIfNeededLocked(raw: SmartDevice, overlay: DeviceOverlay) {
        if (raw.deviceType != DeviceType.ENVIRONMENT) return
        val flow = getOrCreateSampleFlow(raw.id)
        synchronized(flow) {
            if (flow.value.size >= 2) return
            val nowMs = overlay.lastUpdatedEpochMs
            val baseTemp = overlay.temperatureC ?: 28.9
            val baseHum = overlay.humidityPct ?: 64.2
            val baseLux = overlay.effectiveLightLux ?: 145.0

            val seeded = (SEED_HISTORY_POINTS - 1 downTo 0).map { stepsAgo ->
                val pointMs = nowMs - stepsAgo * 2_500L
                val wave = sin(stepsAgo * 0.65)
                val t = round1((baseTemp - wave * 0.25).coerceIn(27.8, 30.6))
                val h = round1((baseHum + wave * 0.45).coerceIn(61.0, 68.0))
                val l = round1((baseLux - cos(stepsAgo * 0.55) * 9.0).coerceIn(40.0, 420.0))
                TelemetrySamplePoint(
                    timestampEpochMs = pointMs,
                    label = TIME_LABEL_FORMATTER.format(Instant.ofEpochMilli(pointMs)),
                    temperatureC = t,
                    humidityPct = h,
                    lightValue = l
                )
            }
            flow.value = seeded
        }
    }

    private fun prependFeedEventLocked(
        device: SmartDevice,
        category: RealtimeEventCategory,
        message: String,
        timestampMs: Long,
        isSimulated: Boolean
    ) {
        val event = RealtimeFeedEvent(
            id = eventIdSeq.getAndIncrement(),
            deviceId = device.id,
            deviceName = device.name.ifBlank { device.id },
            roomName = device.roomName,
            category = category,
            message = message,
            timestampEpochMs = timestampMs,
            isSimulated = isSimulated
        )
        _realtimeFeedEvents.value = (listOf(event) + _realtimeFeedEvents.value).take(MAX_FEED_EVENTS)
    }

    private fun SmartDevice.hasRealNumericEnvironmentTelemetry(): Boolean {
        val env = environmentTelemetry ?: return false
        return env.temperatureC != null || env.humidityPct != null || env.lightLux != null || env.lightRaw != null
    }

    private fun getOrCreateSampleFlow(deviceId: String): MutableStateFlow<List<TelemetrySamplePoint>> =
        sessionSamplesByDevice.computeIfAbsent(deviceId) { MutableStateFlow(emptyList()) }

    private fun appendTelemetryPointDirect(
        deviceId: String,
        epochMs: Long,
        temperatureC: Double?,
        humidityPct: Double?,
        lightValue: Double?
    ) {
        if (temperatureC == null && humidityPct == null && lightValue == null) return
        val flow = getOrCreateSampleFlow(deviceId)
        synchronized(flow) {
            val current = flow.value
            val last = current.lastOrNull()
            val effectiveEpochMs = if (last != null && epochMs <= last.timestampEpochMs) {
                last.timestampEpochMs + 1L
            } else {
                epochMs
            }
            val point = TelemetrySamplePoint(
                timestampEpochMs = effectiveEpochMs,
                label = TIME_LABEL_FORMATTER.format(Instant.ofEpochMilli(effectiveEpochMs)),
                temperatureC = temperatureC,
                humidityPct = humidityPct,
                lightValue = lightValue
            )
            flow.value = (current + point).takeLast(MAX_SESSION_SAMPLES)
        }
    }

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
        private const val MAX_FEED_EVENTS = 40
        private const val SEED_HISTORY_POINTS = 7
        private const val LAMP_LUX_BOOST = 155.0

        private val VIETNAM_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
        private val TIME_LABEL_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(VIETNAM_ZONE)

        private fun round1(value: Double): Double =
            (value * 10.0).roundToInt() / 10.0
    }
}
