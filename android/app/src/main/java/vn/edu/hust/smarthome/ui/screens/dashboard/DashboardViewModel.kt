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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class DashboardKpiSummary(
    val totalDevices: Int = 0,
    val onlineCount: Int = 0,
    val offlineCount: Int = 0,
    val environmentCount: Int = 0,
    val securityCount: Int = 0,
    val activeAlarmCount: Int = 0
)

data class DashboardUiState(
    val user: UserProfile? = null,
    val selectedHomeId: Long? = null,
    val isLoading: Boolean = true,
    val isRefreshingProfile: Boolean = false,
    val autoRefreshEnabled: Boolean = false,
    val devices: List<SmartDevice> = emptyList(),
    val kpi: DashboardKpiSummary = DashboardKpiSummary(),
    val rooms: List<DerivedRoomSummary> = emptyList(),
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val lastSyncedLabel: String? = null
)

class DashboardViewModel(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    initialMutationVersion: Int = 0
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var loadJob: Job? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion

    init {
        observeSession()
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
                        stopAutoRefresh()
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

                    _uiState.update {
                        it.copy(
                            user = user,
                            selectedHomeId = effectiveHomeId
                        )
                    }
                    loadDashboardDevices(silent = false)
                }
        }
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

    fun toggleAutoRefresh(enabled: Boolean) {
        _uiState.update { it.copy(autoRefreshEnabled = enabled) }
        if (enabled) {
            startAutoRefresh()
        } else {
            stopAutoRefresh()
        }
    }

    private fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive && _uiState.value.autoRefreshEnabled) {
                delay(5_000L)
                if (_uiState.value.autoRefreshEnabled) {
                    loadDashboardDevices(silent = true)
                }
            }
        }
    }

    private fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    fun loadDashboardDevices(silent: Boolean = false) {
        val current = _uiState.value
        val user = current.user ?: return

        // Newly self-registered ROLE_USER has homes = []; avoid unauthorized ?homeId= queries
        if (user.homes.isEmpty() && !user.isSystemAdmin) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    devices = emptyList(),
                    kpi = DashboardKpiSummary(),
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
                        val items = res.data.items
                        val kpi = computeKpi(items, res.data.totalElements.toInt())
                        val derivedRooms = deriveRooms(items)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                devices = items,
                                kpi = kpi,
                                rooms = derivedRooms,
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

    private fun computeKpi(items: List<SmartDevice>, totalElements: Int): DashboardKpiSummary {
        val online = items.count { it.connectionStatus == ConnectionStatus.ONLINE }
        val offline = items.count { it.connectionStatus == ConnectionStatus.OFFLINE }
        val env = items.count { it.deviceType == DeviceType.ENVIRONMENT }
        val sec = items.count { it.deviceType == DeviceType.SECURITY }
        val alarms = items.count { it.securityTelemetry?.alarmOn == true }
        return DashboardKpiSummary(
            totalDevices = maxOf(totalElements, items.size),
            onlineCount = online,
            offlineCount = offline,
            environmentCount = env,
            securityCount = sec,
            activeAlarmCount = alarms
        )
    }

    private fun deriveRooms(items: List<SmartDevice>): List<DerivedRoomSummary> {
        if (items.isEmpty()) return emptyList()
        return items
            .groupBy { it.roomId }
            .map { (roomId, roomDevices) ->
                val name = roomDevices.firstNotNullOfOrNull { d ->
                    d.roomName?.takeIf { it.isNotBlank() }
                } ?: if (roomId != null) "Phòng #$roomId" else "Chưa gán phòng"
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
        stopAutoRefresh()
        loadJob?.cancel()
        super.onCleared()
    }
}
