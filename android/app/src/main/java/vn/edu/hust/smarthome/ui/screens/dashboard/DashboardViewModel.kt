package vn.edu.hust.smarthome.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeAutomationDraft
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class DashboardLiveSummary(
    val totalDevices: Int = 0,
    val onlineCount: Int = 0,
    val offlineCount: Int = 0,
    val environmentCount: Int = 0,
    val securityCount: Int = 0,
    val activeAlarmCount: Int = 0,
    val roomTempDisplay: String = "--",
    val humidityDisplay: String = "--",
    val lightDisplay: String = "--",
    val doorSecurityDisplay: String = "--"
)

data class DashboardUiState(
    val user: UserProfile? = null,
    val selectedHomeId: Long? = null,
    val activeHomeName: String = "Ngôi nhà của tôi",
    val isHomeownerRole: Boolean = false,
    val demoSimulationEnabled: Boolean = true,
    val automationState: HomeAutomationDraft = HomeAutomationDraft(),
    val isLoading: Boolean = true,
    val isRefreshingProfile: Boolean = false,
    val autoRefreshEnabled: Boolean = true,
    val devices: List<SmartDevice> = emptyList(),
    val summary: DashboardLiveSummary = DashboardLiveSummary(),
    val rooms: List<DerivedRoomSummary> = emptyList(),
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val lastSyncedLabel: String? = null,
    val snackbarMessage: String? = null
)

class DashboardViewModel(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    initialMutationVersion: Int = 0
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var rawDevices: List<SmartDevice> = emptyList()
    private var rawTotalElements: Int = 0
    private var liveTickerJob: Job? = null
    private var loadJob: Job? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion

    init {
        observeSession()
        observeRealtimeOverlay()
        startLiveTicker()
    }

    private fun observeSession() {
        viewModelScope.launch {
            authRepository.sessionState
                .map { state ->
                    when (state) {
                        is SessionState.Authenticated -> state.user to state.selectedHomeId
                        else -> null
                    }
                }
                .distinctUntilChanged()
                .collect { authPair ->
                    if (authPair == null) {
                        stopLiveTicker()
                        loadJob?.cancel()
                        return@collect
                    }
                    val (user, currentSelectedHomeId) = authPair
                    val effectiveHomeId = when {
                        user.isSystemAdmin -> currentSelectedHomeId
                        currentSelectedHomeId != null &&
                            user.homes.any { it.homeId == currentSelectedHomeId } ->
                            currentSelectedHomeId
                        user.homes.isNotEmpty() -> {
                            val fallback = user.homes.first().homeId
                            authRepository.selectHome(fallback)
                            fallback
                        }
                        else -> null
                    }

                    val activeHome = user.homes.find { it.homeId == effectiveHomeId }
                    val homeName = when {
                        activeHome != null -> activeHome.homeName
                        user.isSystemAdmin -> "Nhà thông minh"
                        else -> "Ngôi nhà của tôi"
                    }
                    val isHomeowner = user.isSystemAdmin ||
                        (activeHome != null && (activeHome.homeRole == HomeRole.OWNER || activeHome.homeRole == HomeRole.ADMIN)) ||
                        (effectiveHomeId != null && user.canControlDevice(effectiveHomeId))

                    _uiState.update {
                        it.copy(
                            user = user,
                            selectedHomeId = effectiveHomeId,
                            activeHomeName = homeName,
                            isHomeownerRole = isHomeowner
                        )
                    }
                    loadDashboardDevices(silent = false)
                }
        }
    }

    private fun observeRealtimeOverlay() {
        viewModelScope.launch {
            combine(
                deviceRepository.demoSimulationEnabled,
                deviceRepository.homeAutomationState,
                deviceRepository.realtimeFeedEvents
            ) { demoEnabled, automation, events ->
                Triple(demoEnabled, automation, events.firstOrNull()?.id ?: 0L)
            }
                .distinctUntilChanged()
                .collect { (demoEnabled, automation, _) ->
                    if (demoEnabled && rawDevices.isNotEmpty()) {
                        // Ensure overlay exists immediately when toggled ON
                        val projectedCheck = deviceRepository.effectiveDevices(rawDevices)
                        val needsInitialSeed = projectedCheck.any {
                            it.deviceType == DeviceType.ENVIRONMENT &&
                                it.environmentTelemetry?.temperatureC == null
                        }
                        if (needsInitialSeed) {
                            deviceRepository.emitDemoTelemetryTick(rawDevices)
                        }
                    }
                    val projected = deviceRepository.effectiveDevices(rawDevices)
                    _uiState.update {
                        it.copy(
                            demoSimulationEnabled = demoEnabled,
                            automationState = automation,
                            devices = projected,
                            summary = computeLiveSummary(projected, rawTotalElements),
                            rooms = deriveRooms(projected)
                        )
                    }
                }
        }
    }

    private fun startLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = viewModelScope.launch {
            var tickCounter = 0
            while (isActive) {
                delay(2_500L)
                val state = _uiState.value
                if (!state.autoRefreshEnabled || state.user == null) continue
                tickCounter++
                if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                    deviceRepository.emitDemoTelemetryTick(rawDevices)
                    val projected = deviceRepository.effectiveDevices(rawDevices)
                    _uiState.update {
                        it.copy(
                            devices = projected,
                            summary = computeLiveSummary(projected, rawTotalElements),
                            rooms = deriveRooms(projected),
                            lastSyncedLabel = currentTimeLabel()
                        )
                    }
                } else if (tickCounter % 2 == 0) {
                    loadDashboardDevices(silent = true)
                }
            }
        }
    }

    private fun stopLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = null
    }

    fun selectHome(homeId: Long?) {
        authRepository.selectHome(homeId)
    }

    fun syncOnExternalMutation(version: Int) {
        if (version > lastSyncedMutationVersion) {
            lastSyncedMutationVersion = version
            loadDashboardDevices(silent = false)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun toggleAutoRefresh(enabled: Boolean) {
        _uiState.update { it.copy(autoRefreshEnabled = enabled) }
    }

    fun executeDeviceCommand(device: SmartDevice, command: DeviceControlCommand) {
        val user = _uiState.value.user ?: return
        if (!user.canControlDevice(device.homeId)) return

        viewModelScope.launch {
            try {
                when (val res = deviceRepository.executeControlCommand(device, command)) {
                    is NetworkResult.Success -> {
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        _uiState.update {
                            it.copy(
                                devices = projected,
                                summary = computeLiveSummary(projected, rawTotalElements),
                                rooms = deriveRooms(projected),
                                snackbarMessage = "${device.name}: ${res.data.summaryLabel}"
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(snackbarMessage = res.error.userMessage)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun applyHomeSecurityScene(mode: String) {
        val user = _uiState.value.user ?: return
        val targets = _uiState.value.devices.filter {
            it.deviceType == DeviceType.SECURITY && user.canControlDevice(it.homeId)
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            try {
                val cmd = DeviceControlCommand.SetSecurityMode(mode)
                targets.forEach { dev ->
                    deviceRepository.executeControlCommand(dev, cmd)
                }
                val projected = deviceRepository.effectiveDevices(rawDevices)
                val label = if (mode.equals("AWAY", ignoreCase = true)) "Vắng nhà" else "Ở nhà"
                _uiState.update {
                    it.copy(
                        devices = projected,
                        summary = computeLiveSummary(projected, rawTotalElements),
                        snackbarMessage = "Đã bật chế độ bảo vệ: $label"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun silenceAllAlarms() {
        val user = _uiState.value.user ?: return
        val targets = _uiState.value.devices.filter {
            it.deviceType == DeviceType.SECURITY &&
                it.securityTelemetry?.alarmOn == true &&
                user.canControlDevice(it.homeId)
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            try {
                val cmd = DeviceControlCommand.SetAlarm(false)
                targets.forEach { dev ->
                    deviceRepository.executeControlCommand(dev, cmd)
                }
                val projected = deviceRepository.effectiveDevices(rawDevices)
                _uiState.update {
                    it.copy(
                        devices = projected,
                        summary = computeLiveSummary(projected, rawTotalElements),
                        snackbarMessage = "Đã tắt còi báo động"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun applyHomeEnvironmentScene(mode: String) {
        val user = _uiState.value.user ?: return
        val targets = _uiState.value.devices.filter {
            it.deviceType == DeviceType.ENVIRONMENT && user.canControlDevice(it.homeId)
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            try {
                val cmd = DeviceControlCommand.SetEnvironmentMode(mode)
                targets.forEach { dev ->
                    deviceRepository.executeControlCommand(dev, cmd)
                }
                val projected = deviceRepository.effectiveDevices(rawDevices)
                val label = if (mode.equals("AUTO", ignoreCase = true)) "Tự động" else "Thủ công"
                _uiState.update {
                    it.copy(
                        devices = projected,
                        summary = computeLiveSummary(projected, rawTotalElements),
                        snackbarMessage = "Đã chuyển vận hành môi trường: $label"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun refreshProfileAndDevices() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true, error = null) }
            try {
                when (val profileRes = authRepository.refreshProfile()) {
                    is NetworkResult.Success -> {
                        _uiState.update { it.copy(isRefreshingProfile = false) }
                        loadDashboardDevices(silent = false)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRefreshingProfile = false,
                                error = profileRes.error,
                                canRetry = profileRes.canRetry
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun loadDashboardDevices(silent: Boolean = false) {
        val current = _uiState.value
        val user = current.user ?: return

        if (user.homes.isEmpty() && !user.isSystemAdmin) {
            rawDevices = emptyList()
            rawTotalElements = 0
            _uiState.update {
                it.copy(
                    isLoading = false,
                    devices = emptyList(),
                    summary = DashboardLiveSummary(),
                    rooms = emptyList(),
                    error = null,
                    lastSyncedLabel = currentTimeLabel()
                )
            }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }
            try {
                val filter = DeviceQueryFilter(
                    homeId = _uiState.value.selectedHomeId,
                    page = 0,
                    size = 100
                )
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        rawDevices = res.data.items
                        rawTotalElements = res.data.totalElements.toInt()
                        if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                            deviceRepository.emitDemoTelemetryTick(rawDevices)
                        }
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        val canCtrlAny = user.isSystemAdmin ||
                            projected.any { user.canControlDevice(it.homeId) } ||
                            (_uiState.value.selectedHomeId?.let { user.canControlDevice(it) } == true)
                        val resolvedHomeName = when {
                            _uiState.value.selectedHomeId != null -> {
                                user.homes.find { it.homeId == _uiState.value.selectedHomeId }?.homeName
                                    ?: "Nhà thông minh"
                            }
                            user.homes.size == 1 -> user.homes.first().homeName
                            projected.map { it.homeId }.distinct().size == 1 -> "Nhà Nhóm 9 - HUST"
                            else -> "Tất cả ngôi nhà"
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                devices = projected,
                                isHomeownerRole = canCtrlAny,
                                activeHomeName = resolvedHomeName,
                                summary = computeLiveSummary(projected, rawTotalElements),
                                rooms = deriveRooms(projected),
                                error = null,
                                lastSyncedLabel = currentTimeLabel()
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = res.error,
                                canRetry = res.canRetry
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun computeLiveSummary(
        items: List<SmartDevice>,
        totalElements: Int
    ): DashboardLiveSummary {
        val online = items.count { it.connectionStatus == ConnectionStatus.ONLINE }
        val offline = items.count { it.connectionStatus == ConnectionStatus.OFFLINE }
        val envDevices = items.filter { it.deviceType == DeviceType.ENVIRONMENT }
        val secDevices = items.filter { it.deviceType == DeviceType.SECURITY }
        val alarms = secDevices.count { it.securityTelemetry?.alarmOn == true }

        val temps = envDevices.mapNotNull { it.environmentTelemetry?.temperatureC }
        val hums = envDevices.mapNotNull { it.environmentTelemetry?.humidityPct }
        val luxes = envDevices.mapNotNull { it.environmentTelemetry?.lightLux }
        val raws = envDevices.mapNotNull { it.environmentTelemetry?.lightRaw }

        val tempDisplay = if (temps.isNotEmpty()) {
            String.format(Locale.US, "%.1f °C", temps.average())
        } else {
            "--"
        }
        val humDisplay = if (hums.isNotEmpty()) {
            String.format(Locale.US, "%.0f %%", hums.average())
        } else {
            "--"
        }
        val lightDisplay = when {
            luxes.isNotEmpty() -> String.format(Locale.US, "%.0f lux", luxes.average())
            raws.isNotEmpty() -> "${raws.first()} mức sáng"
            else -> "--"
        }

        val primarySec = secDevices.firstOrNull()?.securityTelemetry
        val doorSecDisplay = when {
            alarms > 0 -> "Đang báo động!"
            primarySec != null -> {
                val modeStr = when (primarySec.securityMode?.uppercase(Locale.ROOT)) {
                    "AWAY" -> "Vắng nhà"
                    "HOME" -> "Ở nhà"
                    else -> null
                }
                val doorStr = primarySec.servoAngle?.let { angle ->
                    if (angle <= 5) "Cửa đóng" else "Mở ${angle}°"
                }
                listOfNotNull(modeStr, doorStr).joinToString(" • ").ifBlank { "--" }
            }
            else -> "--"
        }

        return DashboardLiveSummary(
            totalDevices = maxOf(totalElements, items.size),
            onlineCount = online,
            offlineCount = offline,
            environmentCount = envDevices.size,
            securityCount = secDevices.size,
            activeAlarmCount = alarms,
            roomTempDisplay = tempDisplay,
            humidityDisplay = humDisplay,
            lightDisplay = lightDisplay,
            doorSecurityDisplay = doorSecDisplay
        )
    }

    private fun deriveRooms(items: List<SmartDevice>): List<DerivedRoomSummary> {
        if (items.isEmpty()) return emptyList()
        return items
            .groupBy { it.roomId }
            .map { (roomId, roomDevices) ->
                val name = roomDevices.firstNotNullOfOrNull { d ->
                    d.roomName?.takeIf { it.isNotBlank() }
                } ?: if (roomId != null) "Phòng #$roomId" else "Chưa xếp phòng"
                DerivedRoomSummary(
                    roomId = roomId,
                    displayName = name,
                    totalDevices = roomDevices.size,
                    onlineDevices = roomDevices.count { it.connectionStatus == ConnectionStatus.ONLINE }
                )
            }
            .sortedWith(compareBy<DerivedRoomSummary> { it.roomId == null }.thenBy { it.displayName })
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    override fun onCleared() {
        stopLiveTicker()
        loadJob?.cancel()
        super.onCleared()
    }
}
