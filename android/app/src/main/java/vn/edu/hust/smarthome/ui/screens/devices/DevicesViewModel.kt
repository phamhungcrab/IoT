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
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.ProvisionedDeviceCredentials
import vn.edu.hust.smarthome.domain.model.RegisterX509DeviceInput
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository

data class ProvisionWizardState(
    val isOpen: Boolean = false,
    val step: Int = 1,
    val targetHomeId: Long? = null,
    val serialNumber: String = "",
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
    val errorMessage: String? = null
) {
    val hasParsedCompletePayload: Boolean
        get() = nonce.isNotBlank() && deviceCert.isNotBlank() && signature.isNotBlank()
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
                    _uiState.update {
                        it.copy(
                            user = user,
                            availableHomes = if (user.isSystemAdmin) it.availableHomes else user.homes.distinctBy { h -> h.homeId },
                            selectedHomeId = effectiveHomeId
                        )
                    }
                    loadFirstPage()
                }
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
            it == DeviceType.ENVIRONMENT || it == DeviceType.SECURITY || it == DeviceType.OTHER
        }
        _uiState.update { it.copy(filterDeviceType = safeType) }
        loadFirstPage()
    }

    fun setConnectionStatusFilter(status: ConnectionStatus?) {
        val safeStatus = status?.takeIf {
            it == ConnectionStatus.ONLINE || it == ConnectionStatus.OFFLINE
        }
        _uiState.update { it.copy(filterConnectionStatus = safeStatus) }
        loadFirstPage()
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
        _uiState.update { it.copy(knownRooms = emptyList(), filterRoomId = null) }
        authRepository.selectHome(homeId)
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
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
                if (user.isSystemAdmin && effectiveHomes.isEmpty()) {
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
                val apiRoomsSummary = if (activeHomeId != null) {
                    when (val rRes = homeRepository.getRooms(homeId = activeHomeId, page = 0, size = 50)) {
                        is NetworkResult.Success -> rRes.data.items.distinctBy { it.id }.map { r ->
                            DerivedRoomSummary(
                                roomId = r.id,
                                displayName = r.name,
                                totalDevices = r.deviceCount.toInt(),
                                onlineDevices = 0
                            )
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
                        val mergedRooms = mergeKnownRooms(
                            existing = apiRoomsSummary + _uiState.value.knownRooms,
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

        _uiState.update {
            it.copy(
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
        _uiState.update { it.copy(provisionWizard = ProvisionWizardState(isOpen = false)) }
    }

    fun selectWizardTargetHome(homeId: Long) {
        _uiState.update {
            it.copy(
                provisionWizard = it.provisionWizard.copy(
                    targetHomeId = homeId,
                    selectedRoomId = null,
                    errorMessage = null
                )
            )
        }
        loadRoomsForWizardHome(homeId)
    }

    private fun loadRoomsForWizardHome(homeId: Long) {
        viewModelScope.launch {
            try {
                when (val res = homeRepository.getRooms(homeId = homeId, page = 0, size = 50)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(wizardRooms = res.data.items.distinctBy { r -> r.id })
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update { it.copy(wizardRooms = emptyList()) }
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
                    provisionWizard = wiz.copy(
                        errorMessage = "Mã Serial gồm 2–64 ký tự chữ, số, dấu chấm, gạch ngang hoặc gạch dưới."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    provisionWizard = wiz.copy(isRequestingChallenge = true, errorMessage = null)
                )
            }
            try {
                when (val res = deviceRepository.requestProvisionChallenge(homeId = homeId, serialNumber = serial)) {
                    is NetworkResult.Success -> {
                        _uiState.update { state ->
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
                        _uiState.update {
                            it.copy(
                                provisionWizard = it.provisionWizard.copy(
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
        val wiz = _uiState.value.provisionWizard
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

                _uiState.update {
                    it.copy(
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
        _uiState.update {
            it.copy(provisionWizard = wiz.copy(pastedDeviceJson = rawInput, errorMessage = null))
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
                    provisionWizard = wiz.copy(errorMessage = "Tên thiết bị phải từ 1–120 ký tự.")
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
                    provisionWizard = wiz.copy(
                        errorMessage = "Vui lòng dán dữ liệu xác nhận từ mạch (hoặc nhập đầy đủ các mục)."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(provisionWizard = wiz.copy(isRegistering = true, errorMessage = null))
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
                        _uiState.update {
                            it.copy(
                                provisionWizard = it.provisionWizard.copy(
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
        searchDebounceJob?.cancel()
        loadJob?.cancel()
        loadMoreJob?.cancel()
        super.onCleared()
    }
}
