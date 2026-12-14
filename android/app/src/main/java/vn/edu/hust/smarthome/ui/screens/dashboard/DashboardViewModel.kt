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
    val activeAlarmCount: Int = 0
)

data class DashboardUiState(
    val user: UserProfile? = null,
    val selectedHomeId: Long? = null,
    val activeHomeName: String = "Ngôi nhà của tôi",
    val isHomeownerRole: Boolean = false,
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

    private fun startLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val state = _uiState.value
                if (!state.autoRefreshEnabled || state.user == null) continue
                loadDashboardDevices(silent = true)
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
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        val canCtrlAny = user.isSystemAdmin ||
                            projected.any { user.canControlHomeownerSecurity(it.homeId) } ||
                            (_uiState.value.selectedHomeId?.let { user.canControlHomeownerSecurity(it) } == true)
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
        val envCount = items.count { it.deviceType == DeviceType.ENVIRONMENT }
        val secDevices = items.filter { it.deviceType == DeviceType.SECURITY }
        val alarms = secDevices.count { it.securityTelemetry?.alarmOn == true }

        return DashboardLiveSummary(
            totalDevices = maxOf(totalElements, items.size),
            onlineCount = online,
            offlineCount = offline,
            environmentCount = envCount,
            securityCount = secDevices.size,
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
