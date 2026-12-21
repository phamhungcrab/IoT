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
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.applyLiveLifecycle
import vn.edu.hust.smarthome.domain.model.applyLiveTelemetry
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository
import vn.edu.hust.smarthome.domain.repository.RealtimeRepository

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
    val availableHomes: List<HomeMembership> = emptyList(),
    val selectedHomeId: Long? = null,
    val activeHomeName: String = "Nhà của tôi",
    val isHomeownerRole: Boolean = false,
    val pendingMyJoinRequests: List<HomeJoinRequest> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshingProfile: Boolean = false,
    val autoRefreshEnabled: Boolean = true,
    val devices: List<SmartDevice> = emptyList(),
    val summary: DashboardLiveSummary = DashboardLiveSummary(),
    val rooms: List<DerivedRoomSummary> = emptyList(),
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val lastSyncedLabel: String? = null,
    val wsConnectionState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED,
    val liveAlerts: List<LiveSecurityAlertEvent> = emptyList(),
    val snackbarMessage: String? = null
)

class DashboardViewModel(
    private val authRepository: AuthRepository,
    private val homeRepository: HomeRepository,
    private val deviceRepository: DeviceRepository,
    private val realtimeRepository: RealtimeRepository? = null,
    initialMutationVersion: Int = 0
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var rawDevices: List<SmartDevice> = emptyList()
    private var rawTotalElements: Int = 0
    private var apiRoomsCache: List<RoomInfo> = emptyList()
    private var liveTickerJob: Job? = null
    private var loadJob: Job? = null
    private var wsSubscriptionJob: Job? = null
    private var observedHomeId: Long? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion
    private var lastRestSyncEpochMs: Long = 0L
    private var hasBeenWsConnected: Boolean = false
    private var needsResyncOnWsReconnect: Boolean = false

    init {
        observeSession()
        observeRealtimeStreams()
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
                        stopRealtimeSubscription()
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
                        ?: _uiState.value.availableHomes.find { it.homeId == effectiveHomeId }
                    val homeName = when {
                        activeHome != null -> activeHome.homeName
                        user.isSystemAdmin -> "Tất cả nhà"
                        else -> "Nhà của tôi"
                    }
                    val isHomeowner = user.isSystemAdmin ||
                        (activeHome != null && activeHome.homeRole.isHomeAdmin) ||
                        (effectiveHomeId != null && user.canControlDevice(effectiveHomeId))

                    val prevState = _uiState.value
                    val homeChanged = prevState.user != null &&
                        (prevState.selectedHomeId != effectiveHomeId || prevState.user.id != user.id)
                    if (homeChanged) {
                        rawDevices = emptyList()
                        rawTotalElements = 0
                        apiRoomsCache = emptyList()
                    }

                    _uiState.update { prev ->
                        prev.copy(
                            user = user,
                            availableHomes = if (user.isSystemAdmin) prev.availableHomes else user.homes.distinctBy { it.homeId },
                            selectedHomeId = effectiveHomeId,
                            activeHomeName = homeName,
                            isHomeownerRole = isHomeowner,
                            isLoading = if (homeChanged) true else prev.isLoading,
                            devices = if (homeChanged) emptyList() else prev.devices,
                            summary = if (homeChanged) DashboardLiveSummary() else prev.summary,
                            rooms = if (homeChanged) emptyList() else prev.rooms,
                            error = if (homeChanged) null else prev.error,
                            liveAlerts = if (homeChanged) emptyList() else prev.liveAlerts
                        )
                    }
                    syncRealtimeSubscription(effectiveHomeId)
                    loadDashboardDevices(silent = false)
                }
        }
    }

    private fun observeRealtimeStreams() {
        val rt = realtimeRepository ?: return
        viewModelScope.launch {
            rt.connectionState.collect { connState ->
                when (connState) {
                    RealtimeConnectionState.RECONNECTING,
                    RealtimeConnectionState.ERROR -> {
                        needsResyncOnWsReconnect = true
                    }
                    RealtimeConnectionState.DISCONNECTED -> {
                        if (hasBeenWsConnected) {
                            needsResyncOnWsReconnect = true
                        }
                    }
                    RealtimeConnectionState.CONNECTED -> {
                        val shouldResync = needsResyncOnWsReconnect
                        hasBeenWsConnected = true
                        needsResyncOnWsReconnect = false
                        if (shouldResync && _uiState.value.autoRefreshEnabled && _uiState.value.user != null) {
                            loadDashboardDevices(silent = true)
                        }
                    }
                    RealtimeConnectionState.CONNECTING -> Unit
                }
                _uiState.update { it.copy(wsConnectionState = connState) }
            }
        }
        viewModelScope.launch {
            rt.telemetryEvents.collect(::applyLiveTelemetryEvent)
        }
        viewModelScope.launch {
            rt.lifecycleEvents.collect(::applyLiveLifecycleEvent)
        }
        viewModelScope.launch {
            rt.alertEvents.collect(::appendLiveAlertEvent)
        }
    }

    private fun resolveRealtimeHomeId(state: DashboardUiState = _uiState.value): Long? {
        return state.selectedHomeId ?: state.availableHomes.singleOrNull()?.homeId
    }

    private fun syncRealtimeSubscription(homeId: Long?) {
        val rt = realtimeRepository ?: return
        if (!_uiState.value.autoRefreshEnabled || homeId == null) {
            stopRealtimeSubscription()
            return
        }
        if (observedHomeId == homeId && wsSubscriptionJob?.isActive == true) {
            return
        }
        wsSubscriptionJob?.cancel()
        observedHomeId = homeId
        wsSubscriptionJob = viewModelScope.launch {
            rt.observeHome(homeId).collect {}
        }
    }

    private fun stopRealtimeSubscription() {
        wsSubscriptionJob?.cancel()
        wsSubscriptionJob = null
        observedHomeId = null
    }

    private fun applyLiveTelemetryEvent(event: LiveTelemetryEvent) {
        val activeHome = _uiState.value.selectedHomeId
        if (activeHome != null && event.homeId != activeHome) return
        val index = rawDevices.indexOfFirst { it.id == event.deviceId }
        if (index < 0) return
        val updatedList = rawDevices.toMutableList()
        updatedList[index] = updatedList[index].applyLiveTelemetry(event)
        rawDevices = updatedList
        val projected = deviceRepository.effectiveDevices(rawDevices)
        _uiState.update {
            it.copy(
                devices = projected,
                summary = computeLiveSummary(projected, rawTotalElements),
                rooms = mergeRoomsWithDevices(apiRoomsCache, projected),
                lastSyncedLabel = currentTimeLabel()
            )
        }
    }

    private fun applyLiveLifecycleEvent(event: LiveLifecycleEvent) {
        val activeHome = _uiState.value.selectedHomeId
        if (activeHome != null && event.homeId != activeHome) return
        val index = rawDevices.indexOfFirst { it.id == event.deviceId }
        if (index < 0) return
        val updatedList = rawDevices.toMutableList()
        updatedList[index] = updatedList[index].applyLiveLifecycle(event)
        rawDevices = updatedList
        val projected = deviceRepository.effectiveDevices(rawDevices)
        _uiState.update {
            it.copy(
                devices = projected,
                summary = computeLiveSummary(projected, rawTotalElements),
                rooms = mergeRoomsWithDevices(apiRoomsCache, projected),
                lastSyncedLabel = currentTimeLabel()
            )
        }
    }

    private fun appendLiveAlertEvent(event: LiveSecurityAlertEvent) {
        val activeHome = _uiState.value.selectedHomeId
        if (activeHome != null && event.homeId != activeHome) return
        _uiState.update { state ->
            val deduped = state.liveAlerts.filterNot { it.localId == event.localId }
            state.copy(
                liveAlerts = (listOf(event) + deduped).take(MAX_SESSION_ALERTS),
                snackbarMessage = "Cảnh báo an ninh: ${event.message}"
            )
        }
    }

    fun dismissAlert(localId: String) {
        _uiState.update { state ->
            state.copy(liveAlerts = state.liveAlerts.filterNot { it.localId == localId })
        }
    }

    fun clearAllAlerts() {
        _uiState.update { it.copy(liveAlerts = emptyList()) }
    }

    private fun startLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = viewModelScope.launch {
            var connectedTicks = 0
            while (isActive) {
                delay(5_000L)
                val state = _uiState.value
                if (!state.autoRefreshEnabled || state.user == null) {
                    connectedTicks = 0
                    continue
                }
                // Fast 5s REST fallback when WS is down; gentle 25s reconciliation when WS is connected
                // so ONLINE/OFFLINE status never drifts if a broker lifecycle event is missed.
                if (realtimeRepository != null && state.wsConnectionState == RealtimeConnectionState.CONNECTED) {
                    connectedTicks++
                    if (connectedTicks < WS_RECONCILE_EVERY_N_TICKS) {
                        continue
                    }
                    connectedTicks = 0
                } else {
                    connectedTicks = 0
                }
                loadDashboardDevices(silent = true)
            }
        }
    }

    fun onScreenResumed() {
        val state = _uiState.value
        if (!state.autoRefreshEnabled || state.user == null) return
        val now = System.currentTimeMillis()
        if (now - lastRestSyncEpochMs >= RESUME_SYNC_MIN_GAP_MS) {
            loadDashboardDevices(silent = true)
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

    fun consumeSnackbar(expected: String? = null) {
        _uiState.update {
            if (expected == null || it.snackbarMessage == expected) {
                it.copy(snackbarMessage = null)
            } else {
                it
            }
        }
    }

    fun toggleAutoRefresh(enabled: Boolean) {
        _uiState.update {
            it.copy(
                autoRefreshEnabled = enabled,
                snackbarMessage = if (enabled) {
                    "Đã bật đồng bộ trực tiếp"
                } else {
                    "Đã tạm dừng đồng bộ trực tiếp"
                }
            )
        }
        syncRealtimeSubscription(if (enabled) resolveRealtimeHomeId() else null)
        if (enabled && _uiState.value.user != null) {
            loadDashboardDevices(silent = true)
        }
    }

    fun refreshProfileAndDevices() {
        if (_uiState.value.isRefreshingProfile) return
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
            loadJob?.cancel()
            loadJob = viewModelScope.launch {
                val pendingReqs = when (
                    val reqRes = homeRepository.getMyJoinRequests(
                        status = JoinRequestStatus.PENDING,
                        page = 0,
                        size = 10
                    )
                ) {
                    is NetworkResult.Success -> reqRes.data.items.distinctBy { it.id }
                    is NetworkResult.Error -> _uiState.value.pendingMyJoinRequests
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        devices = emptyList(),
                        pendingMyJoinRequests = pendingReqs,
                        summary = DashboardLiveSummary(),
                        rooms = emptyList(),
                        error = null,
                        lastSyncedLabel = currentTimeLabel()
                    )
                }
            }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }
            try {
                var effectiveAvailableHomes = if (user.isSystemAdmin) {
                    _uiState.value.availableHomes
                } else {
                    user.homes
                }
                if (user.isSystemAdmin && (!silent || effectiveAvailableHomes.isEmpty())) {
                    when (val homesRes = homeRepository.listHomes(page = 0, size = 50)) {
                        is NetworkResult.Success -> {
                            effectiveAvailableHomes = homesRes.data.items
                                .distinctBy { it.id }
                                .map { detail ->
                                    HomeMembership(
                                        homeId = detail.id,
                                        homeName = detail.name,
                                        homeRole = HomeRole.ADMIN
                                    )
                                }
                        }
                        is NetworkResult.Error -> Unit
                    }
                }

                val selectedHome = _uiState.value.selectedHomeId
                val roomsTargetHomeId = selectedHome
                    ?: effectiveAvailableHomes.singleOrNull()?.homeId
                val apiRooms: List<RoomInfo> = if (roomsTargetHomeId != null) {
                    when (val roomsRes = homeRepository.getRooms(homeId = roomsTargetHomeId, page = 0, size = 50)) {
                        is NetworkResult.Success -> roomsRes.data.items.distinctBy { it.id }
                        is NetworkResult.Error -> emptyList()
                    }
                } else {
                    emptyList()
                }

                val filter = DeviceQueryFilter(
                    homeId = selectedHome,
                    page = 0,
                    size = 100
                )
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        lastRestSyncEpochMs = System.currentTimeMillis()
                        rawDevices = res.data.items.distinctBy { it.id }
                        rawTotalElements = res.data.totalElements.toInt()
                        apiRoomsCache = apiRooms
                        val projected = deviceRepository.effectiveDevices(rawDevices)
                        val canCtrlAny = user.isSystemAdmin ||
                            projected.any { user.canControlHomeownerSecurity(it.homeId) } ||
                            (selectedHome?.let { user.canControlHomeownerSecurity(it) } == true)
                        val distinctHomeIds = projected.map { it.homeId }.distinct()
                        val resolvedHomeName = when {
                            selectedHome != null -> {
                                effectiveAvailableHomes.find { it.homeId == selectedHome }?.homeName
                                    ?: user.homes.find { it.homeId == selectedHome }?.homeName
                                    ?: "Nhà thông minh"
                            }
                            effectiveAvailableHomes.size == 1 -> effectiveAvailableHomes.first().homeName
                            distinctHomeIds.size == 1 -> {
                                val onlyHomeId = distinctHomeIds.first()
                                effectiveAvailableHomes.find { it.homeId == onlyHomeId }?.homeName
                                    ?: user.homes.find { it.homeId == onlyHomeId }?.homeName
                                    ?: "Nhà thông minh"
                            }
                            else -> "Tất cả nhà"
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                availableHomes = effectiveAvailableHomes,
                                pendingMyJoinRequests = emptyList(),
                                devices = projected,
                                isHomeownerRole = canCtrlAny,
                                activeHomeName = resolvedHomeName,
                                summary = computeLiveSummary(projected, rawTotalElements),
                                rooms = mergeRoomsWithDevices(apiRooms, projected),
                                error = null,
                                lastSyncedLabel = currentTimeLabel()
                            )
                        }
                        val wsTargetHomeId = selectedHome ?: effectiveAvailableHomes.singleOrNull()?.homeId
                        syncRealtimeSubscription(wsTargetHomeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                availableHomes = effectiveAvailableHomes,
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

    private fun mergeRoomsWithDevices(
        apiRooms: List<RoomInfo>,
        items: List<SmartDevice>
    ): List<DerivedRoomSummary> {
        if (apiRooms.isEmpty() && items.isEmpty()) return emptyList()
        val devicesByRoom = items.groupBy { it.roomId }
        val result = mutableListOf<DerivedRoomSummary>()
        val coveredRoomIds = mutableSetOf<Long>()

        apiRooms.forEach { room ->
            coveredRoomIds += room.id
            val roomDevs = devicesByRoom[room.id].orEmpty()
            result += DerivedRoomSummary(
                roomId = room.id,
                displayName = room.name,
                totalDevices = maxOf(room.deviceCount.toInt(), roomDevs.size),
                onlineDevices = roomDevs.count { it.connectionStatus == ConnectionStatus.ONLINE }
            )
        }

        devicesByRoom.forEach { (roomId, roomDevices) ->
            if (roomId != null && roomId in coveredRoomIds) return@forEach
            val name = roomDevices.firstNotNullOfOrNull { d ->
                d.roomName?.takeIf { it.isNotBlank() }
            } ?: if (roomId != null) "Phòng #$roomId" else "Chưa xếp phòng"
            result += DerivedRoomSummary(
                roomId = roomId,
                displayName = name,
                totalDevices = roomDevices.size,
                onlineDevices = roomDevices.count { it.connectionStatus == ConnectionStatus.ONLINE }
            )
        }

        return result.sortedWith(
            compareBy<DerivedRoomSummary> { it.roomId == null }.thenBy { it.displayName }
        )
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    override fun onCleared() {
        stopLiveTicker()
        stopRealtimeSubscription()
        loadJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_SESSION_ALERTS = 20
        private const val WS_RECONCILE_EVERY_N_TICKS = 5
        private const val RESUME_SYNC_MIN_GAP_MS = 3_000L
    }
}
