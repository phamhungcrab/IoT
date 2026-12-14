package vn.edu.hust.smarthome.ui.screens.realtime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.RealtimeFeedEvent
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class RealtimeUiState(
    val user: UserProfile? = null,
    val selectedHomeId: Long? = null,
    val demoSimulationEnabled: Boolean = true,
    val devices: List<SmartDevice> = emptyList(),
    val selectedDeviceId: String? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val lastTickLabel: String? = null,
    val snackbarMessage: String? = null
) {
    val selectedDevice: SmartDevice?
        get() = devices.find { it.id == selectedDeviceId } ?: devices.firstOrNull()

    val canControlSelected: Boolean
        get() {
            val d = selectedDevice ?: return false
            return user?.canControlDevice(d.homeId) == true
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RealtimeViewModel(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    initialDeviceId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RealtimeUiState(
            demoSimulationEnabled = deviceRepository.demoSimulationEnabled.value,
            selectedDeviceId = initialDeviceId
        )
    )
    val uiState: StateFlow<RealtimeUiState> = _uiState.asStateFlow()

    val feedEvents: StateFlow<List<RealtimeFeedEvent>> = deviceRepository.realtimeFeedEvents

    val selectedSamples: StateFlow<List<TelemetrySamplePoint>> = _uiState
        .map { it.selectedDevice?.id }
        .distinctUntilChanged()
        .flatMapLatest { deviceId ->
            if (deviceId != null) {
                deviceRepository.observeSessionSamples(deviceId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private var rawDevices: List<SmartDevice> = emptyList()
    private var loadJob: Job? = null
    private var tickerJob: Job? = null

    init {
        observeSession()
        observeOverlayState()
        startRealtimeTicker()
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
                .collect { pair ->
                    if (pair == null) {
                        tickerJob?.cancel()
                        loadJob?.cancel()
                        return@collect
                    }
                    val (user, selectedHomeId) = pair
                    val effectiveHomeId = when {
                        user.isSystemAdmin -> selectedHomeId
                        selectedHomeId != null && user.homes.any { it.homeId == selectedHomeId } ->
                            selectedHomeId
                        user.homes.isNotEmpty() -> user.homes.first().homeId
                        else -> null
                    }
                    _uiState.update {
                        it.copy(
                            user = user,
                            selectedHomeId = effectiveHomeId
                        )
                    }
                    loadDevices(silent = false)
                }
        }
    }

    private fun observeOverlayState() {
        viewModelScope.launch {
            combine(
                deviceRepository.demoSimulationEnabled,
                deviceRepository.homeAutomationState,
                deviceRepository.realtimeFeedEvents
            ) { demoEnabled, automation, events ->
                Triple(demoEnabled, automation, events.firstOrNull()?.id ?: 0L)
            }
                .distinctUntilChanged()
                .collect { (demoEnabled, _, _) ->
                    if (demoEnabled && rawDevices.isNotEmpty()) {
                        val check = deviceRepository.effectiveDevices(rawDevices)
                        if (check.any {
                                it.deviceType == DeviceType.ENVIRONMENT &&
                                    it.environmentTelemetry?.temperatureC == null
                            }
                        ) {
                            deviceRepository.emitDemoTelemetryTick(rawDevices)
                        }
                    }
                    val projected = deviceRepository.effectiveDevices(rawDevices)
                    _uiState.update {
                        it.copy(
                            demoSimulationEnabled = demoEnabled,
                            devices = projected,
                            selectedDeviceId = resolveSelectedDeviceId(
                                currentId = it.selectedDeviceId,
                                devices = projected
                            ),
                            lastTickLabel = currentTimeLabel()
                        )
                    }
                }
        }
    }

    private fun startRealtimeTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                delay(2_500L)
                if (_uiState.value.user == null) continue
                tickCount++
                if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                    deviceRepository.emitDemoTelemetryTick(rawDevices)
                    val projected = deviceRepository.effectiveDevices(rawDevices)
                    _uiState.update {
                        it.copy(
                            devices = projected,
                            lastTickLabel = currentTimeLabel()
                        )
                    }
                } else if (tickCount % 2 == 0) {
                    loadDevices(silent = true)
                }
            }
        }
    }

    fun selectDevice(deviceId: String) {
        _uiState.update { it.copy(selectedDeviceId = deviceId) }
    }

    fun applyExternalDeviceSelection(deviceId: String?) {
        if (!deviceId.isNullOrBlank() && _uiState.value.selectedDeviceId != deviceId) {
            _uiState.update { it.copy(selectedDeviceId = deviceId) }
        }
    }

    fun setDemoSimulation(enabled: Boolean) {
        deviceRepository.setDemoSimulationEnabled(enabled)
        if (enabled && rawDevices.isNotEmpty()) {
            deviceRepository.emitDemoTelemetryTick(rawDevices)
        }
        val projected = deviceRepository.effectiveDevices(rawDevices)
        _uiState.update {
            it.copy(
                demoSimulationEnabled = enabled,
                devices = projected,
                lastTickLabel = currentTimeLabel()
            )
        }
    }

    fun executeCommand(command: DeviceControlCommand) {
        val device = _uiState.value.selectedDevice ?: return
        if (!_uiState.value.canControlSelected) return

        viewModelScope.launch {
            try {
                when (val res = deviceRepository.executeControlCommand(device, command)) {
                    is NetworkResult.Success -> {
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        _uiState.update {
                            it.copy(
                                devices = projected,
                                lastTickLabel = currentTimeLabel(),
                                snackbarMessage = "${device.name}: ${res.data.summaryLabel}"
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(snackbarMessage = res.error.userMessage) }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun loadDevices(silent: Boolean = false) {
        val user = _uiState.value.user ?: return
        if (user.homes.isEmpty() && !user.isSystemAdmin) {
            rawDevices = emptyList()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    devices = emptyList(),
                    error = null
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
                        if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                            deviceRepository.emitDemoTelemetryTick(rawDevices)
                        }
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                devices = projected,
                                selectedDeviceId = resolveSelectedDeviceId(
                                    currentId = it.selectedDeviceId,
                                    devices = projected
                                ),
                                error = null,
                                lastTickLabel = currentTimeLabel()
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

    private fun resolveSelectedDeviceId(
        currentId: String?,
        devices: List<SmartDevice>
    ): String? {
        if (devices.isEmpty()) return null
        if (currentId != null && devices.any { it.id == currentId }) {
            return currentId
        }
        return devices.firstOrNull { it.deviceType == DeviceType.ENVIRONMENT }?.id
            ?: devices.first().id
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    override fun onCleared() {
        tickerJob?.cancel()
        loadJob?.cancel()
        super.onCleared()
    }
}
