package vn.edu.hust.smarthome.ui.screens.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import vn.edu.hust.smarthome.core.ble.BleProvisionSession
import vn.edu.hust.smarthome.core.ble.BleProvisioningClient
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.BleDiscoveredDevice
import vn.edu.hust.smarthome.domain.model.BleProvisionConfigPayload
import vn.edu.hust.smarthome.domain.model.BleProvisionErrorCode
import vn.edu.hust.smarthome.domain.model.BleProvisionException
import vn.edu.hust.smarthome.domain.model.BleProvisionPhase
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceQrPayload
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent
import vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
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

enum class ProvisionMode { BLE, MANUAL }

data class ProvisionWizardState(
    val isOpen: Boolean = false,
    val mode: ProvisionMode = ProvisionMode.BLE,
    val step: Int = 1,
    val targetHomeId: Long? = null,
    val serialNumber: String = "",
    val scannedModelCode: String? = null,
    val scannedCertSerialHex: String? = null,
    val isQrScannerOpen: Boolean = false,
    val nonce: String = "",
    val expiresInSeconds: Long = 180L,
    val isRequestingChallenge: Boolean = false,
    val deviceName: String = "",
    val selectedRoomId: Long? = null,
    val pastedDeviceJson: String = "",
    val deviceCert: String = "",
    val intermediateCert: String = "",
    val signature: String = "",
    val showManualFields: Boolean = false,
    val isRegistering: Boolean = false,
    val blePhase: BleProvisionPhase = BleProvisionPhase.IDLE,
    val bleStatusMessage: String? = null,
    val bleDiscoveredDevices: List<BleDiscoveredDevice> = emptyList(),
    val bleConnectedDevice: BleDiscoveredDevice? = null,
    val wifiSsid: String = "",
    val wifiPassword: String = "",
    val errorMessage: String? = null
) {
    val hasParsedCompletePayload: Boolean
        get() = nonce.isNotBlank() && deviceCert.isNotBlank() && signature.isNotBlank()

    val isBleBusy: Boolean
        get() = blePhase in setOf(
            BleProvisionPhase.SCANNING,
            BleProvisionPhase.CONNECTING,
            BleProvisionPhase.READING_CERTS,
            BleProvisionPhase.SIGNING_NONCE,
            BleProvisionPhase.REGISTERING_BACKEND,
            BleProvisionPhase.WRITING_CONFIG,
            BleProvisionPhase.WAITING_REBOOT
        )

    val isNonCancellableBleBusy: Boolean
        get() = blePhase in setOf(
            BleProvisionPhase.REGISTERING_BACKEND,
            BleProvisionPhase.WRITING_CONFIG,
            BleProvisionPhase.WAITING_REBOOT
        )
}

data class DevicesUiState(
    val user: UserProfile? = null,
    val availableHomes: List<HomeMembership> = emptyList(),
    val selectedHomeId: Long? = null,
    val keyword: String = "",
    val filterDeviceType: DeviceType? = null,
    val filterConnectionStatus: ConnectionStatus? = null,
    val filterRoomId: Long? = null,
    val knownRooms: List<DerivedRoomSummary> = emptyList(),
    val wizardRooms: List<RoomInfo> = emptyList(),
    val devices: List<SmartDevice> = emptyList(),
    val currentPage: Int = 0,
    val totalElements: Long = 0L,
    val hasNext: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val loadMoreError: AppError? = null,
    val provisionWizard: ProvisionWizardState = ProvisionWizardState(),
    val issuedCredentials: Pair<String, ProvisionedDeviceCredentials>? = null,
    val wsConnectionState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED,
    val snackbarMessage: String? = null
) {
    val hasActiveFilters: Boolean
        get() = keyword.isNotBlank() ||
            filterDeviceType != null ||
            filterConnectionStatus != null ||
            filterRoomId != null

    val writableHomes: List<HomeMembership>
        get() = if (user?.isSystemAdmin == true) {
            availableHomes
        } else {
            availableHomes.filter { it.homeRole.isHomeAdmin }
        }

    val canAddDevice: Boolean
        get() = writableHomes.isNotEmpty()
}

class DevicesViewModel(
    private val authRepository: AuthRepository,
    private val homeRepository: HomeRepository,
    private val deviceRepository: DeviceRepository,
    private val realtimeRepository: RealtimeRepository? = null,
    private val bleProvisioningClient: BleProvisioningClient? = null,
    initialRoomId: Long? = null,
    initialMutationVersion: Int = 0,
    private val onDeviceMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState(filterRoomId = initialRoomId))
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    private var rawDevices: List<SmartDevice> = emptyList()
    private var searchDebounceJob: Job? = null
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var wsSubscriptionJob: Job? = null
    private var observedHomeId: Long? = null
    private var hasBeenWsConnected: Boolean = false
    private var needsResyncOnWsReconnect: Boolean = false
    private var bleScanJob: Job? = null
    private var bleScanTimeoutJob: Job? = null
    private var bleActionJob: Job? = null
    private var wizardRoomsJob: Job? = null
    private var wizardRequestJob: Job? = null
    private var activeBleSession: BleProvisionSession? = null
    private var lastSyncedMutationVersion: Int = initialMutationVersion

    init {
        observeRealtimeStreams()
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
                        stopRealtimeSubscription()
                        cleanupBleResources()
                        wizardRoomsJob?.cancel()
                        wizardRequestJob?.cancel()
                        loadJob?.cancel()
                        loadMoreJob?.cancel()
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
                    val prev = _uiState.value
                    val homeChanged = prev.user != null &&
                        (prev.selectedHomeId != effectiveHomeId || prev.user.id != user.id)
                    if (homeChanged) {
                        rawDevices = emptyList()
                    }
                    _uiState.update { state ->
                        state.copy(
                            user = user,
                            availableHomes = if (user.isSystemAdmin) state.availableHomes else user.homes.distinctBy { h -> h.homeId },
                            selectedHomeId = effectiveHomeId,
                            isLoading = if (homeChanged) true else state.isLoading,
                            devices = if (homeChanged) emptyList() else state.devices,
                            knownRooms = if (homeChanged) emptyList() else state.knownRooms,
                            filterRoomId = if (homeChanged) null else state.filterRoomId,
                            currentPage = if (homeChanged) 0 else state.currentPage,
                            totalElements = if (homeChanged) 0L else state.totalElements,
                            hasNext = if (homeChanged) false else state.hasNext,
                            error = if (homeChanged) null else state.error,
                            loadMoreError = if (homeChanged) null else state.loadMoreError
                        )
                    }
                    syncRealtimeSubscription(effectiveHomeId)
                    loadFirstPage()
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
                        if (shouldResync && _uiState.value.user != null && _uiState.value.currentPage == 0) {
                            loadFirstPage()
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
    }

    private fun syncRealtimeSubscription(homeId: Long?) {
        val rt = realtimeRepository ?: return
        if (homeId == null) {
            stopRealtimeSubscription()
            return
        }
        if (observedHomeId == homeId && wsSubscriptionJob?.isActive == true) return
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
        val idx = rawDevices.indexOfFirst { it.id == event.deviceId }
        if (idx < 0) return
        val copy = rawDevices.toMutableList()
        copy[idx] = copy[idx].applyLiveTelemetry(event)
        rawDevices = copy
        val visible = deviceRepository.effectiveDevices(rawDevices)
        _uiState.update { it.copy(devices = visible) }
    }

    private fun applyLiveLifecycleEvent(event: LiveLifecycleEvent) {
        val activeHome = _uiState.value.selectedHomeId
        if (activeHome != null && event.homeId != activeHome) return
        val idx = rawDevices.indexOfFirst { it.id == event.deviceId }
        if (idx < 0) return
        val copy = rawDevices.toMutableList()
        copy[idx] = copy[idx].applyLiveLifecycle(event)
        rawDevices = copy
        val visible = deviceRepository.effectiveDevices(rawDevices)
        _uiState.update { it.copy(devices = visible) }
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
            it == DeviceType.ENVIRONMENT || it == DeviceType.SECURITY || it == DeviceType.OTHER
        }
        if (_uiState.value.filterDeviceType == safeType) return
        _uiState.update { it.copy(filterDeviceType = safeType) }
        loadFirstPage()
    }

    fun setConnectionStatusFilter(status: ConnectionStatus?) {
        val safeStatus = status?.takeIf {
            it == ConnectionStatus.ONLINE || it == ConnectionStatus.OFFLINE
        }
        if (_uiState.value.filterConnectionStatus == safeStatus) return
        _uiState.update { it.copy(filterConnectionStatus = safeStatus) }
        loadFirstPage()
    }

    fun clearTypeAndStatusFilters() {
        val cur = _uiState.value
        if (cur.filterDeviceType == null && cur.filterConnectionStatus == null) return
        _uiState.update {
            it.copy(
                filterDeviceType = null,
                filterConnectionStatus = null
            )
        }
        loadFirstPage()
    }

    fun setRoomFilter(roomId: Long?) {
        if (_uiState.value.filterRoomId == roomId) return
        _uiState.update { it.copy(filterRoomId = roomId) }
        loadFirstPage()
    }

    fun clearAllFilters() {
        searchDebounceJob?.cancel()
        if (!_uiState.value.hasActiveFilters) return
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
        _uiState.update { it.copy(knownRooms = emptyList(), filterRoomId = null) }
        authRepository.selectHome(homeId)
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

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun refreshProfileAndDevices() {
        val user = _uiState.value.user ?: return
        if (user.homes.isEmpty() && !user.isSystemAdmin) {
            loadJob?.cancel()
            loadJob = viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                try {
                    when (val res = authRepository.refreshProfile()) {
                        is NetworkResult.Success -> loadFirstPage()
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
        } else {
            loadFirstPage()
        }
    }

    fun loadFirstPage() {
        val user = _uiState.value.user ?: return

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
                var effectiveHomes = if (user.isSystemAdmin) {
                    _uiState.value.availableHomes
                } else {
                    user.homes.distinctBy { it.homeId }
                }
                if (user.isSystemAdmin) {
                    when (val homesRes = homeRepository.listHomes(page = 0, size = 50)) {
                        is NetworkResult.Success -> {
                            effectiveHomes = homesRes.data.items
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

                val activeHomeId = _uiState.value.selectedHomeId
                    ?: effectiveHomes.singleOrNull()?.homeId
                var apiRoomsLoaded = false
                val apiRoomsSummary = if (activeHomeId != null) {
                    when (val rRes = homeRepository.getRooms(homeId = activeHomeId, page = 0, size = 50)) {
                        is NetworkResult.Success -> {
                            apiRoomsLoaded = true
                            rRes.data.items.distinctBy { it.id }.map { r ->
                                DerivedRoomSummary(
                                    roomId = r.id,
                                    displayName = r.name,
                                    totalDevices = r.deviceCount.toInt(),
                                    onlineDevices = 0
                                )
                            }
                        }
                        is NetworkResult.Error -> emptyList()
                    }
                } else {
                    emptyList()
                }

                val filter = buildQueryFilter(page = 0)
                when (val res = deviceRepository.getDevices(filter)) {
                    is NetworkResult.Success -> {
                        val pageData = res.data
                        rawDevices = pageData.items.distinctBy { it.id }
                        val visible = deviceRepository.effectiveDevices(rawDevices)
                        val baseRooms = if (apiRoomsLoaded) {
                            apiRoomsSummary
                        } else {
                            apiRoomsSummary + _uiState.value.knownRooms
                        }
                        val mergedRooms = mergeKnownRooms(
                            existing = baseRooms,
                            devices = visible
                        )
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                availableHomes = effectiveHomes,
                                devices = visible,
                                knownRooms = mergedRooms,
                                currentPage = pageData.page,
                                totalElements = pageData.totalElements,
                                hasNext = pageData.hasNext,
                                error = null
                            )
                        }
                        syncRealtimeSubscription(activeHomeId)
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                availableHomes = effectiveHomes,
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
                        val visible = deviceRepository.effectiveDevices(rawDevices)
                        val mergedRooms = mergeKnownRooms(current.knownRooms, visible)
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
        return DeviceQueryFilter(
            homeId = s.selectedHomeId,
            roomId = s.filterRoomId,
            deviceType = s.filterDeviceType,
            connectionStatus = s.filterConnectionStatus,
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

    // --- 2-Step Device Onboarding Wizard (Chủ nhà / System Admin) ---
    fun openProvisionWizard() {
        val state = _uiState.value
        val writable = state.writableHomes
        if (writable.isEmpty()) return
        val defaultHomeId = state.selectedHomeId?.takeIf { sel ->
            writable.any { it.homeId == sel }
        } ?: writable.first().homeId

        cleanupBleResources()
        wizardRoomsJob?.cancel()
        wizardRequestJob?.cancel()
        _uiState.update {
            it.copy(
                wizardRooms = emptyList(),
                provisionWizard = ProvisionWizardState(
                    isOpen = true,
                    step = 1,
                    targetHomeId = defaultHomeId
                )
            )
        }
        loadRoomsForWizardHome(defaultHomeId)
    }

    fun closeProvisionWizard() {
        cleanupBleResources()
        wizardRoomsJob?.cancel()
        wizardRoomsJob = null
        wizardRequestJob?.cancel()
        wizardRequestJob = null
        _uiState.update { it.copy(provisionWizard = ProvisionWizardState(isOpen = false)) }
    }

    fun setWizardMode(mode: ProvisionMode) {
        val current = _uiState.value.provisionWizard
        if (current.mode == mode || current.isRegistering || current.isBleBusy) return
        stopBleScan()
        _uiState.update { state ->
            val wiz = state.provisionWizard
            val resetStepToOne = mode == ProvisionMode.BLE &&
                (wiz.bleConnectedDevice == null || !wiz.hasParsedCompletePayload)
            state.copy(
                provisionWizard = wiz.copy(
                    mode = mode,
                    step = if (resetStepToOne) 1 else wiz.step,
                    blePhase = if (mode == ProvisionMode.MANUAL) BleProvisionPhase.IDLE else wiz.blePhase,
                    bleStatusMessage = if (mode == ProvisionMode.MANUAL) null else wiz.bleStatusMessage,
                    errorMessage = null
                )
            )
        }
    }

    fun setQrScannerOpen(open: Boolean) {
        _uiState.update {
            it.copy(provisionWizard = it.provisionWizard.copy(isQrScannerOpen = open))
        }
    }

    fun onQrPayloadScanned(payload: DeviceQrPayload) {
        _uiState.update { state ->
            val currentName = state.provisionWizard.deviceName
            state.copy(
                provisionWizard = state.provisionWizard.copy(
                    isQrScannerOpen = false,
                    serialNumber = payload.serialNumber,
                    scannedModelCode = payload.modelCode,
                    scannedCertSerialHex = payload.certSerialHex,
                    deviceName = currentName.ifBlank { payload.serialNumber },
                    errorMessage = null
                ),
                snackbarMessage = "Đã quét mã QR: ${payload.serialNumber}"
            )
        }
    }

    fun updateWizardWifiSsid(ssid: String) {
        _uiState.update {
            it.copy(provisionWizard = it.provisionWizard.copy(wifiSsid = ssid, errorMessage = null))
        }
    }

    fun updateWizardWifiPassword(password: String) {
        _uiState.update {
            it.copy(provisionWizard = it.provisionWizard.copy(wifiPassword = password, errorMessage = null))
        }
    }

    fun startBleScan() {
        val ble = bleProvisioningClient ?: run {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(
                        blePhase = BleProvisionPhase.ERROR,
                        bleStatusMessage = "Tính năng cài đặt qua Bluetooth chưa khả dụng trên điện thoại này."
                    )
                )
            }
            return
        }
        stopBleScan()
        bleActionJob?.cancel()
        bleActionJob = null
        runCatching { activeBleSession?.close() }
        activeBleSession = null
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    step = 1,
                    blePhase = BleProvisionPhase.SCANNING,
                    bleStatusMessage = "Đang tìm thiết bị SmartHome ở gần…",
                    bleDiscoveredDevices = emptyList(),
                    bleConnectedDevice = null,
                    nonce = "",
                    deviceCert = "",
                    intermediateCert = "",
                    signature = "",
                    errorMessage = null
                )
            )
        }
        bleScanJob = viewModelScope.launch {
            try {
                ble.scanDevices(timeoutMs = 12_000L).collect { list ->
                    _uiState.update {
                        it.copy(
                            provisionWizard = it.provisionWizard.copy(
                                bleDiscoveredDevices = list
                            )
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                bleScanTimeoutJob?.cancel()
                bleScanTimeoutJob = null
                val msg = friendlyBleErrorMessage(t, "Không thể tìm thiết bị qua Bluetooth.")
                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            blePhase = BleProvisionPhase.ERROR,
                            bleStatusMessage = msg,
                            errorMessage = msg
                        )
                    )
                }
            }
        }
        bleScanTimeoutJob = viewModelScope.launch {
            delay(12_000L)
            if (_uiState.value.provisionWizard.blePhase == BleProvisionPhase.SCANNING) {
                bleScanJob?.cancel()
                bleScanJob = null
                val foundCount = _uiState.value.provisionWizard.bleDiscoveredDevices.size
                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            blePhase = if (foundCount > 0) BleProvisionPhase.IDLE else BleProvisionPhase.ERROR,
                            bleStatusMessage = if (foundCount > 0) {
                                "Đã tìm thấy $foundCount thiết bị ở gần."
                            } else {
                                "Không tìm thấy thiết bị nào ở gần. Hãy kiểm tra thiết bị đã bật nguồn và ở chế độ cài đặt chưa."
                            }
                        )
                    )
                }
            }
        }
    }

    fun stopBleScan() {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        bleScanJob?.cancel()
        bleScanJob = null
        if (_uiState.value.provisionWizard.blePhase == BleProvisionPhase.SCANNING) {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(
                        blePhase = BleProvisionPhase.IDLE,
                        bleStatusMessage = null
                    )
                )
            }
        }
    }

    fun connectAndAttestBle(target: BleDiscoveredDevice) {
        val ble = bleProvisioningClient ?: return
        val homeId = _uiState.value.provisionWizard.targetHomeId ?: return
        stopBleScan()
        bleActionJob?.cancel()
        bleActionJob = viewModelScope.launch {
            try {
                runCatching { activeBleSession?.close() }
                activeBleSession = null

                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            blePhase = BleProvisionPhase.CONNECTING,
                            bleStatusMessage = "Đang kết nối với ${target.name}…",
                            errorMessage = null
                        )
                    )
                }
                val session = ble.connect(target.address)
                activeBleSession = session

                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            blePhase = BleProvisionPhase.READING_CERTS,
                            bleStatusMessage = "Đang đọc thông tin bảo mật từ thiết bị…",
                            bleConnectedDevice = target
                        )
                    )
                }
                val info = session.readDeviceInfo()
                _uiState.update { state ->
                    state.copy(
                        provisionWizard = state.provisionWizard.copy(
                            serialNumber = info.serialNumber,
                            scannedModelCode = info.modelCode.ifBlank { state.provisionWizard.scannedModelCode },
                            deviceName = state.provisionWizard.deviceName.ifBlank { info.serialNumber },
                            bleStatusMessage = "Đang tạo mã xác thực cho ${info.serialNumber}…"
                        )
                    )
                }

                val challengeRes = deviceRepository.requestProvisionChallenge(
                    homeId = homeId,
                    serialNumber = info.serialNumber
                )
                val challenge = when (challengeRes) {
                    is NetworkResult.Success -> challengeRes.data
                    is NetworkResult.Error -> {
                        throw IllegalStateException(challengeRes.error.userMessage)
                    }
                }

                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            nonce = challenge.nonce,
                            expiresInSeconds = challenge.expiresInSeconds,
                            blePhase = BleProvisionPhase.SIGNING_NONCE,
                            bleStatusMessage = "Đang xác thực thiết bị…"
                        )
                    )
                }
                val attestation = session.readCertificatesAndSignNonce(info, challenge.nonce)
                _uiState.update { state ->
                    if (!state.provisionWizard.isOpen) return@update state
                    state.copy(
                        provisionWizard = state.provisionWizard.copy(
                            step = 2,
                            nonce = challenge.nonce,
                            deviceCert = attestation.deviceCertBase64,
                            intermediateCert = attestation.intermediateCertBase64,
                            signature = attestation.signatureBase64,
                            blePhase = BleProvisionPhase.IDLE,
                            bleStatusMessage = "Đã xác thực thiết bị thành công.",
                            errorMessage = null
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                runCatching { activeBleSession?.close() }
                activeBleSession = null
                val msg = friendlyBleErrorMessage(t, "Không thể kết nối hoặc xác thực thiết bị qua Bluetooth.")
                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            blePhase = BleProvisionPhase.ERROR,
                            bleStatusMessage = msg,
                            errorMessage = msg
                        )
                    )
                }
            }
        }
    }

    fun registerAndSendBleConfig() {
        val wiz = _uiState.value.provisionWizard
        val homeId = wiz.targetHomeId ?: return
        val ble = bleProvisioningClient ?: return
        val targetDevice = wiz.bleConnectedDevice ?: return
        if (wiz.isRegistering || wiz.isBleBusy) return

        val trimmedName = wiz.deviceName.trim()
        val trimmedSsid = wiz.wifiSsid.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(provisionWizard = it.provisionWizard.copy(errorMessage = "Tên thiết bị phải từ 1 đến 120 ký tự."))
            }
            return
        }
        if (trimmedSsid.isEmpty()) {
            _uiState.update {
                it.copy(provisionWizard = it.provisionWizard.copy(errorMessage = "Vui lòng nhập tên mạng Wi-Fi."))
            }
            return
        }
        if (!wiz.hasParsedCompletePayload) {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(
                        errorMessage = "Chưa có thông tin xác thực từ thiết bị. Vui lòng kết nối lại qua Bluetooth."
                    )
                )
            }
            return
        }

        bleActionJob?.cancel()
        bleActionJob = viewModelScope.launch {
            var issuedCreds: ProvisionedDeviceCredentials? = null
            try {
                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            isRegistering = true,
                            blePhase = BleProvisionPhase.REGISTERING_BACKEND,
                            bleStatusMessage = "Đang đăng ký thiết bị với máy chủ…",
                            errorMessage = null
                        )
                    )
                }
                val regRes = deviceRepository.registerDeviceX509(
                    homeId = homeId,
                    input = RegisterX509DeviceInput(
                        deviceName = trimmedName,
                        roomId = wiz.selectedRoomId,
                        nonce = wiz.nonce.trim(),
                        deviceCert = wiz.deviceCert.trim(),
                        intermediateCert = wiz.intermediateCert.trim().takeIf { it.isNotEmpty() },
                        signature = wiz.signature.trim()
                    )
                )
                val creds = when (regRes) {
                    is NetworkResult.Success -> regRes.data
                    is NetworkResult.Error -> throw IllegalStateException(regRes.error.userMessage)
                }
                issuedCreds = creds

                _uiState.update {
                    it.copy(
                        provisionWizard = it.provisionWizard.copy(
                            isRegistering = false,
                            blePhase = BleProvisionPhase.WRITING_CONFIG,
                            bleStatusMessage = "Đang gửi cấu hình Wi-Fi tới thiết bị…"
                        )
                    )
                }
                val session = activeBleSession ?: ble.connect(targetDevice.address).also {
                    activeBleSession = it
                }
                session.writeProvisionConfigAndWaitStatus(
                    BleProvisionConfigPayload(
                        deviceName = trimmedName,
                        wifiSsid = trimmedSsid,
                        wifiPassword = wiz.wifiPassword,
                        mqttHost = creds.mqttHost,
                        mqttPort = creds.mqttPort,
                        accessToken = creds.accessToken
                    )
                )
                runCatching { session.close() }
                activeBleSession = null
                _uiState.update {
                    it.copy(
                        provisionWizard = ProvisionWizardState(isOpen = false),
                        snackbarMessage = "Đã cài đặt \"$trimmedName\" thành công. Thiết bị đang khởi động lại để kết nối Wi-Fi."
                    )
                }
                onDeviceMutated()
                loadFirstPage()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                runCatching { activeBleSession?.close() }
                activeBleSession = null
                if (issuedCreds != null) {
                    // Registered on backend, BLE push failed — surface credentials dialog so user never loses token
                    _uiState.update {
                        it.copy(
                            provisionWizard = ProvisionWizardState(isOpen = false),
                            issuedCredentials = trimmedName to issuedCreds,
                            snackbarMessage = "Đã đăng ký thiết bị nhưng chưa gửi được cấu hình qua Bluetooth. Bạn có thể sao chép mã kết nối bên dưới."
                        )
                    }
                    onDeviceMutated()
                    loadFirstPage()
                } else {
                    val msg = friendlyBleErrorMessage(t, "Không thể hoàn tất cài đặt thiết bị qua Bluetooth.")
                    _uiState.update {
                        it.copy(
                            provisionWizard = it.provisionWizard.copy(
                                isRegistering = false,
                                blePhase = BleProvisionPhase.ERROR,
                                bleStatusMessage = msg,
                                errorMessage = msg
                            )
                        )
                    }
                }
            }
        }
    }

    private fun friendlyBleErrorMessage(error: Throwable, fallback: String): String {
        val bleErr = error as? BleProvisionException
            ?: return error.message?.takeIf { it.isNotBlank() } ?: fallback
        return when (bleErr.code) {
            BleProvisionErrorCode.BLUETOOTH_UNAVAILABLE ->
                "Điện thoại này không hỗ trợ kết nối Bluetooth năng lượng thấp."
            BleProvisionErrorCode.BLUETOOTH_OFF ->
                "Vui lòng bật Bluetooth để tìm và kết nối thiết bị."
            BleProvisionErrorCode.PERMISSION_MISSING ->
                "Ứng dụng chưa được cấp quyền Bluetooth. Vui lòng cấp quyền để tiếp tục."
            BleProvisionErrorCode.SCAN_TIMEOUT ->
                "Không tìm thấy thiết bị nào ở gần. Hãy đưa điện thoại lại gần thiết bị và thử lại."
            BleProvisionErrorCode.CONNECT_FAILED ->
                "Không thể kết nối Bluetooth với thiết bị. Hãy kiểm tra thiết bị đã bật nguồn và ở gần điện thoại."
            BleProvisionErrorCode.SERVICE_NOT_FOUND ->
                "Thiết bị này chưa ở chế độ cài đặt hoặc không tương thích."
            BleProvisionErrorCode.GATT_ERROR ->
                "Kết nối Bluetooth bị gián đoạn. Vui lòng đưa điện thoại lại gần thiết bị và thử lại."
            BleProvisionErrorCode.SIGNING_FAILED ->
                "Không thể xác thực thiết bị. Vui lòng thử kết nối lại."
            BleProvisionErrorCode.TIMEOUT ->
                "Quá thời gian chờ phản hồi từ thiết bị. Vui lòng thử lại."
            BleProvisionErrorCode.PROTOCOL_ERROR ->
                "Thiết bị không chấp nhận cấu hình Wi-Fi. Vui lòng kiểm tra lại tên và mật khẩu Wi-Fi."
            BleProvisionErrorCode.CANCELLED ->
                "Đã hủy kết nối Bluetooth."
        }
    }

    private fun cleanupBleResources() {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        bleScanJob?.cancel()
        bleScanJob = null
        bleActionJob?.cancel()
        bleActionJob = null
        runCatching { activeBleSession?.close() }
        activeBleSession = null
    }

    fun selectWizardTargetHome(homeId: Long) {
        val current = _uiState.value.provisionWizard
        if (current.targetHomeId == homeId) return
        cleanupBleResources()
        wizardRequestJob?.cancel()
        wizardRequestJob = null
        _uiState.update { state ->
            state.copy(
                wizardRooms = emptyList(),
                provisionWizard = state.provisionWizard.copy(
                    targetHomeId = homeId,
                    selectedRoomId = null,
                    step = 1,
                    nonce = "",
                    deviceCert = "",
                    intermediateCert = "",
                    signature = "",
                    pastedDeviceJson = "",
                    bleConnectedDevice = null,
                    blePhase = BleProvisionPhase.IDLE,
                    bleStatusMessage = null,
                    isRequestingChallenge = false,
                    errorMessage = null
                )
            )
        }
        loadRoomsForWizardHome(homeId)
    }

    private fun loadRoomsForWizardHome(homeId: Long) {
        wizardRoomsJob?.cancel()
        wizardRoomsJob = viewModelScope.launch {
            try {
                when (val res = homeRepository.getRooms(homeId = homeId, page = 0, size = 50)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            if (state.provisionWizard.targetHomeId != homeId) return@update state
                            state.copy(wizardRooms = res.data.items.distinctBy { r -> r.id })
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { state ->
                            if (state.provisionWizard.targetHomeId != homeId) return@update state
                            state.copy(wizardRooms = emptyList())
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun updateWizardSerial(serial: String) {
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    serialNumber = serial,
                    errorMessage = null
                )
            )
        }
    }

    fun requestProvisionChallenge() {
        val wiz = _uiState.value.provisionWizard
        val homeId = wiz.targetHomeId ?: return
        if (wiz.isRequestingChallenge) return

        val serial = wiz.serialNumber.trim()
        val serialRegex = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{1,63}$")
        if (!serialRegex.matches(serial)) {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(
                        errorMessage = "Số sê-ri thiết bị gồm 2–64 ký tự (chữ, số, dấu chấm, gạch ngang hoặc gạch dưới)."
                    )
                )
            }
            return
        }

        wizardRequestJob?.cancel()
        wizardRequestJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(isRequestingChallenge = true, errorMessage = null)
                )
            }
            try {
                when (val res = deviceRepository.requestProvisionChallenge(homeId = homeId, serialNumber = serial)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
                            if (!state.provisionWizard.isOpen) return@update state
                            val currentName = state.provisionWizard.deviceName
                            state.copy(
                                provisionWizard = state.provisionWizard.copy(
                                    isRequestingChallenge = false,
                                    nonce = res.data.nonce,
                                    expiresInSeconds = res.data.expiresInSeconds,
                                    deviceName = currentName.ifBlank { serial },
                                    errorMessage = null
                                )
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { state ->
                            if (!state.provisionWizard.isOpen) return@update state
                            state.copy(
                                provisionWizard = state.provisionWizard.copy(
                                    isRequestingChallenge = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun goToWizardStep(step: Int) {
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    step = step.coerceIn(1, 2),
                    errorMessage = null
                )
            )
        }
    }

    fun updateWizardDeviceName(name: String) {
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    deviceName = name,
                    errorMessage = null
                )
            )
        }
    }

    fun selectWizardRoom(roomId: Long?) {
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    selectedRoomId = roomId,
                    errorMessage = null
                )
            )
        }
    }

    fun toggleWizardManualFields(show: Boolean) {
        _uiState.update {
            it.copy(provisionWizard = it.provisionWizard.copy(showManualFields = show))
        }
    }

    fun updateWizardManualFields(
        transform: (ProvisionWizardState) -> ProvisionWizardState
    ) {
        _uiState.update { it.copy(provisionWizard = transform(it.provisionWizard)) }
    }

    fun pasteDeviceAttestationJson(rawInput: String) {
        val startIdx = rawInput.indexOf('{')
        val endIdx = rawInput.lastIndexOf('}')
        if (startIdx >= 0 && endIdx > startIdx) {
            val jsonCandidate = rawInput.substring(startIdx, endIdx + 1)
            val parsed = runCatching { JSONObject(jsonCandidate) }.getOrNull()
            if (parsed != null) {
                val cert = parsed.optString("device_cert")
                    .ifBlank { parsed.optString("deviceCert") }
                val interCert = parsed.optString("intermediate_cert")
                    .ifBlank { parsed.optString("intermediateCert") }
                val sig = parsed.optString("signature")
                val parsedNonce = parsed.optString("nonce")
                val parsedSerial = parsed.optString("serial_number")
                    .ifBlank { parsed.optString("serialNumber") }

                _uiState.update { state ->
                    val wiz = state.provisionWizard
                    state.copy(
                        provisionWizard = wiz.copy(
                            pastedDeviceJson = rawInput,
                            deviceCert = cert.ifBlank { wiz.deviceCert },
                            intermediateCert = interCert.ifBlank { wiz.intermediateCert },
                            signature = sig.ifBlank { wiz.signature },
                            nonce = parsedNonce.ifBlank { wiz.nonce },
                            deviceName = wiz.deviceName.ifBlank { parsedSerial },
                            errorMessage = null
                        )
                    )
                }
                return
            }
        }
        _uiState.update { state ->
            state.copy(
                provisionWizard = state.provisionWizard.copy(
                    pastedDeviceJson = rawInput,
                    errorMessage = null
                )
            )
        }
    }

    fun submitRegisterDeviceX509() {
        val wiz = _uiState.value.provisionWizard
        val homeId = wiz.targetHomeId ?: return
        if (wiz.isRegistering) return

        val trimmedName = wiz.deviceName.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(errorMessage = "Tên thiết bị phải từ 1 đến 120 ký tự.")
                )
            }
            return
        }
        val trimmedNonce = wiz.nonce.trim()
        val trimmedCert = wiz.deviceCert.trim()
        val trimmedSig = wiz.signature.trim()
        if (trimmedNonce.isEmpty() || trimmedCert.isEmpty() || trimmedSig.isEmpty()) {
            _uiState.update {
                it.copy(
                    provisionWizard = it.provisionWizard.copy(
                        errorMessage = "Vui lòng dán dữ liệu xác thực từ thiết bị hoặc nhập đầy đủ các mục."
                    )
                )
            }
            return
        }

        wizardRequestJob?.cancel()
        wizardRequestJob = viewModelScope.launch {
            _uiState.update {
                it.copy(provisionWizard = it.provisionWizard.copy(isRegistering = true, errorMessage = null))
            }
            try {
                val input = RegisterX509DeviceInput(
                    deviceName = trimmedName,
                    roomId = wiz.selectedRoomId,
                    nonce = trimmedNonce,
                    deviceCert = trimmedCert,
                    intermediateCert = wiz.intermediateCert.trim().takeIf { it.isNotEmpty() },
                    signature = trimmedSig
                )
                when (val res = deviceRepository.registerDeviceX509(homeId = homeId, input = input)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                provisionWizard = ProvisionWizardState(isOpen = false),
                                issuedCredentials = trimmedName to res.data,
                                snackbarMessage = "Đã thêm thiết bị \"$trimmedName\" thành công."
                            )
                        }
                        onDeviceMutated()
                        loadFirstPage()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { state ->
                            if (!state.provisionWizard.isOpen) return@update state
                            state.copy(
                                provisionWizard = state.provisionWizard.copy(
                                    isRegistering = false,
                                    errorMessage = res.error.userMessage
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun dismissIssuedCredentials() {
        _uiState.update { it.copy(issuedCredentials = null) }
    }

    override fun onCleared() {
        stopRealtimeSubscription()
        cleanupBleResources()
        wizardRoomsJob?.cancel()
        wizardRequestJob?.cancel()
        searchDebounceJob?.cancel()
        loadJob?.cancel()
        loadMoreJob?.cancel()
        super.onCleared()
    }
}
