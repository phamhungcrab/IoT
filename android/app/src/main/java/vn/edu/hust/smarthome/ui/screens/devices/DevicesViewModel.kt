package vn.edu.hust.smarthome.ui.screens.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class DevicesUiState(
    val user: UserProfile? = null,
    val selectedHomeId: Long? = null,
    val keyword: String = "",
    val filterDeviceType: DeviceType? = null,
    val filterConnectionStatus: ConnectionStatus? = null,
    val filterRoomId: Long? = null,
    val knownRooms: List<DerivedRoomSummary> = emptyList(),
    val devices: List<SmartDevice> = emptyList(),
    val currentPage: Int = 0,
    val totalElements: Long = 0L,
    val hasNext: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val loadMoreError: AppError? = null,
    val snackbarMessage: String? = null
) {
    val hasActiveFilters: Boolean
        get() = keyword.isNotBlank() ||
            filterDeviceType != null ||
            filterConnectionStatus != null ||
            filterRoomId != null
}

class DevicesViewModel(
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    initialRoomId: Long? = null,
    initialMutationVersion: Int = 0
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState(filterRoomId = initialRoomId))
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    private var rawDevices: List<SmartDevice> = emptyList()
    private var searchDebounceJob: Job? = null
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var tickerJob: Job? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion

    init {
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
                    loadFirstPage()
                }
        }

        viewModelScope.launch {
            combine(
                deviceRepository.demoSimulationEnabled,
                deviceRepository.homeAutomationState,
                deviceRepository.realtimeFeedEvents
            ) { demoEnabled, automation, events ->
                Triple(demoEnabled, automation, events.firstOrNull()?.id ?: 0L)
            }
                .distinctUntilChanged()
                .collect {
                    reprojectVisibleDevices()
                }
        }

        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(2_500L)
                if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                    deviceRepository.emitDemoTelemetryTick(rawDevices)
                    reprojectVisibleDevices()
                }
            }
        }
    }

    private fun reprojectVisibleDevices() {
        val projectedAll = deviceRepository.effectiveDevices(rawDevices)
        val statusFilter = _uiState.value.filterConnectionStatus
        val filtered = if (statusFilter != null && deviceRepository.demoSimulationEnabled.value) {
            projectedAll.filter { it.connectionStatus == statusFilter }
        } else {
            projectedAll
        }
        val mergedRooms = mergeKnownRooms(_uiState.value.knownRooms, projectedAll)
        _uiState.update {
            it.copy(
                devices = filtered,
                knownRooms = mergedRooms
            )
        }
    }

    fun applyExternalRoomFilter(roomId: Long?) {
        if (_uiState.value.filterRoomId != roomId) {
            _uiState.update { it.copy(filterRoomId = roomId) }
            loadFirstPage()
        }
    }

    fun syncOnExternalMutation(version: Int) {
        if (version > lastSyncedMutationVersion) {
            lastSyncedMutationVersion = version
            loadFirstPage()
        }
    }

    fun onKeywordChanged(newKeyword: String) {
        _uiState.update { it.copy(keyword = newKeyword) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(350L)
            loadFirstPage()
        }
    }

    fun submitSearchNow() {
        searchDebounceJob?.cancel()
        loadFirstPage()
    }

    fun setDeviceTypeFilter(deviceType: DeviceType?) {
        val safeType = deviceType?.takeIf {
            it == DeviceType.ENVIRONMENT || it == DeviceType.SECURITY
        }
        _uiState.update { it.copy(filterDeviceType = safeType) }
        loadFirstPage()
    }

    fun setConnectionStatusFilter(status: ConnectionStatus?) {
        val safeStatus = status?.takeIf {
            it == ConnectionStatus.ONLINE || it == ConnectionStatus.OFFLINE
        }
        _uiState.update { it.copy(filterConnectionStatus = safeStatus) }
        if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
            reprojectVisibleDevices()
        } else {
            loadFirstPage()
        }
    }

    fun setRoomFilter(roomId: Long?) {
        _uiState.update { it.copy(filterRoomId = roomId) }
        loadFirstPage()
    }

    fun clearAllFilters() {
        searchDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                keyword = "",
                filterDeviceType = null,
                filterConnectionStatus = null,
                filterRoomId = null
            )
        }
        loadFirstPage()
    }

    fun selectHome(homeId: Long?) {
        authRepository.selectHome(homeId)
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun executeQuickCommand(device: SmartDevice, command: DeviceControlCommand) {
        val user = _uiState.value.user ?: return
        if (!user.canControlDevice(device.homeId)) return

        viewModelScope.launch {
            try {
                when (val res = deviceRepository.executeControlCommand(device, command)) {
                    is NetworkResult.Success -> {
                        reprojectVisibleDevices()
                        _uiState.update {
                            it.copy(snackbarMessage = "${device.name}: ${res.data.summaryLabel}")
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

    fun loadFirstPage() {
        if (_uiState.value.user == null) return

        loadJob?.cancel()
        loadMoreJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    error = null,
                    loadMoreError = null
                )
            }
            try {
                val filter = buildQueryFilter(page = 0)
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        val pageData = res.data
                        rawDevices = pageData.items
                        if (deviceRepository.demoSimulationEnabled.value && rawDevices.isNotEmpty()) {
                            deviceRepository.emitDemoTelemetryTick(rawDevices)
                        }
                        val projectedAll = deviceRepository.effectiveDevices(rawDevices)
                        val statusFilter = _uiState.value.filterConnectionStatus
                        val visible = if (statusFilter != null && deviceRepository.demoSimulationEnabled.value) {
                            projectedAll.filter { it.connectionStatus == statusFilter }
                        } else {
                            projectedAll
                        }
                        val mergedRooms = mergeKnownRooms(
                            existing = _uiState.value.knownRooms,
                            devices = projectedAll
                        )
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                devices = visible,
                                knownRooms = mergedRooms,
                                currentPage = pageData.page,
                                totalElements = if (statusFilter != null && deviceRepository.demoSimulationEnabled.value) {
                                    visible.size.toLong()
                                } else {
                                    pageData.totalElements
                                },
                                hasNext = pageData.hasNext,
                                error = null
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

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasNext) return

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            try {
                val nextPage = current.currentPage + 1
                val filter = buildQueryFilter(page = nextPage)
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        val pageData = res.data
                        rawDevices = (rawDevices + pageData.items).distinctBy { it.id }
                        if (deviceRepository.demoSimulationEnabled.value && pageData.items.isNotEmpty()) {
                            deviceRepository.emitDemoTelemetryTick(pageData.items)
                        }
                        val projectedAll = deviceRepository.effectiveDevices(rawDevices)
                        val statusFilter = _uiState.value.filterConnectionStatus
                        val visible = if (statusFilter != null && deviceRepository.demoSimulationEnabled.value) {
                            projectedAll.filter { it.connectionStatus == statusFilter }
                        } else {
                            projectedAll
                        }
                        val mergedRooms = mergeKnownRooms(current.knownRooms, projectedAll)
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                devices = visible,
                                knownRooms = mergedRooms,
                                currentPage = pageData.page,
                                totalElements = pageData.totalElements,
                                hasNext = pageData.hasNext,
                                loadMoreError = null
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                loadMoreError = res.error
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun buildQueryFilter(page: Int): DeviceQueryFilter {
        val s = _uiState.value
        val wireStatus = if (deviceRepository.demoSimulationEnabled.value) {
            null
        } else {
            s.filterConnectionStatus
        }
        return DeviceQueryFilter(
            homeId = s.selectedHomeId,
            roomId = s.filterRoomId,
            deviceType = s.filterDeviceType,
            connectionStatus = wireStatus,
            keyword = s.keyword.trim().takeIf { it.isNotEmpty() },
            page = page,
            size = 20,
            sort = "createdAt,desc"
        )
    }

    private fun mergeKnownRooms(
        existing: List<DerivedRoomSummary>,
        devices: List<SmartDevice>
    ): List<DerivedRoomSummary> {
        val fromDevices = devices
            .filter { it.roomId != null }
            .groupBy { it.roomId }
            .map { (rId, list) ->
                val rName = list.firstNotNullOfOrNull { d -> d.roomName?.takeIf { it.isNotBlank() } }
                    ?: "Phòng #$rId"
                DerivedRoomSummary(
                    roomId = rId,
                    displayName = rName,
                    totalDevices = list.size,
                    onlineDevices = list.count { it.connectionStatus == ConnectionStatus.ONLINE }
                )
            }
        return (fromDevices + existing)
            .filter { it.roomId != null }
            .distinctBy { it.roomId }
            .sortedBy { it.displayName }
    }

    override fun onCleared() {
        searchDebounceJob?.cancel()
        loadJob?.cancel()
        loadMoreJob?.cancel()
        tickerJob?.cancel()
        super.onCleared()
    }
}
