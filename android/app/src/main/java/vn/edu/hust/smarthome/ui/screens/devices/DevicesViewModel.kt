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
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.CreateDeviceInput
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class CreateDeviceFormState(
    val isOpen: Boolean = false,
    val id: String = "",
    val homeIdText: String = "",
    val roomIdText: String = "",
    val name: String = "",
    val tbDeviceId: String = "",
    val tbDeviceName: String = "",
    val deviceType: DeviceType = DeviceType.ENVIRONMENT,
    val fieldErrors: Map<String, String> = emptyMap(),
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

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
    val createForm: CreateDeviceFormState = CreateDeviceFormState(),
    val snackbarMessage: String? = null
) {
    val canCreateDevice: Boolean
        get() {
            val u = user ?: return false
            if (u.isSystemAdmin) return true
            val hId = selectedHomeId ?: return false
            return u.canCreateOrEditDevice(hId)
        }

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
    initialMutationVersion: Int = 0,
    private val onDeviceMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState(filterRoomId = initialRoomId))
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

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
                    if (pair == null) return@collect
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
        val safeType = deviceType?.takeIf { it == DeviceType.ENVIRONMENT || it == DeviceType.SECURITY }
        _uiState.update { it.copy(filterDeviceType = safeType) }
        loadFirstPage()
    }

    fun setConnectionStatusFilter(status: ConnectionStatus?) {
        val safeStatus = status?.takeIf { it == ConnectionStatus.ONLINE || it == ConnectionStatus.OFFLINE }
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
        authRepository.selectHome(homeId)
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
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
                        val mergedRooms = mergeKnownRooms(
                            existing = _uiState.value.knownRooms,
                            devices = pageData.items
                        )
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                devices = pageData.items,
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
                        val combined = (current.devices + pageData.items).distinctBy { it.id }
                        val mergedRooms = mergeKnownRooms(current.knownRooms, combined)
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                devices = combined,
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

    fun openCreateDialog() {
        val state = _uiState.value
        val defaultHomeId = state.selectedHomeId
            ?: state.user?.homes?.firstOrNull()?.homeId
            ?: state.devices.firstOrNull()?.homeId
        _uiState.update {
            it.copy(
                createForm = CreateDeviceFormState(
                    isOpen = true,
                    homeIdText = defaultHomeId?.toString().orEmpty(),
                    roomIdText = it.filterRoomId?.toString().orEmpty(),
                    deviceType = it.filterDeviceType ?: DeviceType.ENVIRONMENT
                )
            )
        }
    }

    fun closeCreateDialog() {
        _uiState.update { it.copy(createForm = CreateDeviceFormState(isOpen = false)) }
    }

    fun updateCreateForm(transform: (CreateDeviceFormState) -> CreateDeviceFormState) {
        _uiState.update { it.copy(createForm = transform(it.createForm)) }
    }

    fun submitCreateDevice() {
        val form = _uiState.value.createForm
        if (form.isSubmitting) return

        val errors = mutableMapOf<String, String>()
        val idTrim = form.id.trim()
        val nameTrim = form.name.trim()
        val tbIdTrim = form.tbDeviceId.trim()
        val tbNameTrim = form.tbDeviceName.trim()
        val homeIdVal = form.homeIdText.trim().toLongOrNull()
        val roomText = form.roomIdText.trim()
        val roomIdVal = if (roomText.isEmpty()) null else roomText.toLongOrNull()

        if (idTrim.length !in 2..64 || !DEVICE_ID_REGEX.matches(idTrim)) {
            errors["id"] = "Mã thiết bị (2–64 ký tự) chỉ gồm chữ, số, gạch dưới (_) hoặc gạch ngang (-)."
        }
        if (homeIdVal == null || homeIdVal <= 0L) {
            errors["home_id"] = "Home ID không hợp lệ."
        }
        if (roomText.isNotEmpty() && (roomIdVal == null || roomIdVal <= 0L)) {
            errors["room_id"] = "Room ID phải là số nguyên dương (hoặc để trống)."
        }
        if (nameTrim.isEmpty() || nameTrim.length > 120) {
            errors["name"] = "Tên hiển thị phải từ 1–120 ký tự."
        }
        if (tbIdTrim.isEmpty() || tbIdTrim.length > 64) {
            errors["tb_device_id"] = "ThingsBoard Device ID phải từ 1–64 ký tự."
        }
        if (tbNameTrim.isEmpty() || tbNameTrim.length > 100) {
            errors["tb_device_name"] = "ThingsBoard Device Name phải từ 1–100 ký tự."
        }
        if (form.deviceType != DeviceType.ENVIRONMENT && form.deviceType != DeviceType.SECURITY) {
            errors["device_type"] = "Vui lòng chọn loại ENVIRONMENT hoặc SECURITY."
        }

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(createForm = form.copy(fieldErrors = errors, generalError = null))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    createForm = form.copy(
                        isSubmitting = true,
                        fieldErrors = emptyMap(),
                        generalError = null
                    )
                )
            }
            try {
                val input = CreateDeviceInput(
                    id = idTrim,
                    homeId = homeIdVal!!,
                    roomId = roomIdVal,
                    name = nameTrim,
                    tbDeviceId = tbIdTrim,
                    tbDeviceName = tbNameTrim,
                    deviceType = form.deviceType
                )
                when (val res = deviceRepository.createDevice(input)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                createForm = CreateDeviceFormState(isOpen = false),
                                snackbarMessage = "Đã tạo thiết bị \"${res.data.name}\" thành công."
                            )
                        }
                        lastSyncedMutationVersion++
                        onDeviceMutated()
                        loadFirstPage()
                    }
                    is NetworkResult.Error -> {
                        val fieldMap = if (res.error is AppError.ValidationError) {
                            res.error.fieldErrors
                        } else {
                            emptyMap()
                        }
                        _uiState.update {
                            it.copy(
                                createForm = it.createForm.copy(
                                    isSubmitting = false,
                                    fieldErrors = fieldMap,
                                    generalError = res.error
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

    companion object {
        private val DEVICE_ID_REGEX = Regex("^[a-zA-Z0-9_-]+$")
    }
}
