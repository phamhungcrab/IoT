package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.RotatedDeviceToken
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository
import vn.edu.hust.smarthome.domain.repository.HomeRepository

data class RenameAndMoveDialogState(
    val isOpen: Boolean = false,
    val nameText: String = "",
    val selectedRoomId: Long? = null,
    val nameError: String? = null,
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class DeviceDetailUiState(
    val deviceId: String,
    val user: UserProfile? = null,
    val device: SmartDevice? = null,
    val availableRooms: List<RoomInfo> = emptyList(),
    val autoPollEnabled: Boolean = true,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val renameMoveDialog: RenameAndMoveDialogState = RenameAndMoveDialogState(),
    val showRotateTokenConfirm: Boolean = false,
    val isRotatingToken: Boolean = false,
    val rotatedTokenResult: RotatedDeviceToken? = null,
    val showDeleteDeviceConfirm: Boolean = false,
    val isDeletingDevice: Boolean = false,
    val isDeleted: Boolean = false,
    val snackbarMessage: String? = null
) {
    val canControlEnvironment: Boolean
        get() {
            val d = device ?: return false
            return user?.canControlBasicEnvironment(d.homeId) == true
        }

    val canControlSecurityAndManage: Boolean
        get() {
            val d = device ?: return false
            return user?.canControlHomeownerSecurity(d.homeId) == true
        }
}

class DeviceDetailViewModel(
    private val deviceId: String,
    private val authRepository: AuthRepository,
    private val homeRepository: HomeRepository,
    private val deviceRepository: DeviceRepository,
    private val onDeviceMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceDetailUiState(deviceId = deviceId))
    val uiState: StateFlow<DeviceDetailUiState> = _uiState.asStateFlow()

    val sessionSamples: StateFlow<List<TelemetrySamplePoint>> =
        deviceRepository.observeSessionSamples(deviceId)

    private var rawDevice: SmartDevice? = null
    private var liveTickerJob: Job? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                val user = (state as? SessionState.Authenticated)?.user
                _uiState.update { it.copy(user = user) }
            }
        }

        refreshDeviceDetail(silent = false)
        startLiveTicker()
    }

    private fun startLiveTicker() {
        liveTickerJob?.cancel()
        liveTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                if (!_uiState.value.autoPollEnabled) continue
                refreshDeviceDetail(silent = true)
            }
        }
    }

    fun toggleAutoPoll(enabled: Boolean) {
        _uiState.update { it.copy(autoPollEnabled = enabled) }
    }

    fun refreshDeviceDetail(silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }
            try {
                when (val res = deviceRepository.getDeviceDetail(deviceId)) {
                    is NetworkResult.Success -> {
                        rawDevice = res.data
                        val rooms = if (!silent || _uiState.value.availableRooms.isEmpty()) {
                            when (val rRes = homeRepository.getRooms(homeId = res.data.homeId, page = 0, size = 50)) {
                                is NetworkResult.Success -> rRes.data.items.distinctBy { it.id }
                                is NetworkResult.Error -> _uiState.value.availableRooms
                            }
                        } else {
                            _uiState.value.availableRooms
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                device = deviceRepository.effectiveDevice(res.data),
                                availableRooms = rooms,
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

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    // Simple Consumer Rename & Room Move Dialog (PATCH /smarthome/api/v1/devices/{deviceId})
    fun openRenameAndMoveDialog() {
        val d = rawDevice ?: _uiState.value.device ?: return
        _uiState.update {
            it.copy(
                renameMoveDialog = RenameAndMoveDialogState(
                    isOpen = true,
                    nameText = d.name,
                    selectedRoomId = d.roomId
                )
            )
        }
        viewModelScope.launch {
            try {
                when (val rRes = homeRepository.getRooms(homeId = d.homeId, page = 0, size = 50)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(availableRooms = rRes.data.items.distinctBy { r -> r.id })
                        }
                    }
                    is NetworkResult.Error -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun closeRenameAndMoveDialog() {
        _uiState.update { it.copy(renameMoveDialog = RenameAndMoveDialogState(isOpen = false)) }
    }

    fun updateRenameText(name: String) {
        _uiState.update {
            it.copy(
                renameMoveDialog = it.renameMoveDialog.copy(
                    nameText = name,
                    nameError = null,
                    generalError = null
                )
            )
        }
    }

    fun selectRenameMoveRoom(roomId: Long?) {
        _uiState.update {
            it.copy(
                renameMoveDialog = it.renameMoveDialog.copy(
                    selectedRoomId = roomId,
                    generalError = null
                )
            )
        }
    }

    fun submitRenameAndMove() {
        val dlg = _uiState.value.renameMoveDialog
        if (dlg.isSubmitting) return

        val trimmedName = dlg.nameText.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            _uiState.update {
                it.copy(
                    renameMoveDialog = dlg.copy(
                        nameError = "Vui lòng nhập tên thiết bị (1–120 ký tự)."
                    )
                )
            }
            return
        }

        val targetRoomId = dlg.selectedRoomId
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    renameMoveDialog = dlg.copy(
                        isSubmitting = true,
                        nameError = null,
                        generalError = null
                    )
                )
            }
            try {
                val input = PatchDeviceInput(
                    name = trimmedName,
                    roomId = targetRoomId,
                    clearRoom = targetRoomId == null
                )
                when (val res = deviceRepository.patchDevice(deviceId, input)) {
                    is NetworkResult.Success -> {
                        rawDevice = res.data
                        _uiState.update {
                            it.copy(
                                device = deviceRepository.effectiveDevice(res.data),
                                renameMoveDialog = RenameAndMoveDialogState(isOpen = false),
                                snackbarMessage = "Đã cập nhật tên và phòng cho thiết bị."
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                renameMoveDialog = it.renameMoveDialog.copy(
                                    isSubmitting = false,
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

    // Rotate Connection Token (POST /devices/{deviceId}/rotate-token)
    fun toggleRotateTokenConfirm(show: Boolean) {
        _uiState.update { it.copy(showRotateTokenConfirm = show) }
    }

    fun dismissRotatedToken() {
        _uiState.update { it.copy(rotatedTokenResult = null) }
    }

    fun confirmRotateDeviceToken() {
        if (!_uiState.value.canControlSecurityAndManage || _uiState.value.isRotatingToken) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRotatingToken = true) }
            try {
                when (val res = deviceRepository.rotateDeviceToken(deviceId)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isRotatingToken = false,
                                showRotateTokenConfirm = false,
                                rotatedTokenResult = res.data,
                                snackbarMessage = "Đã cấp lại Mã kết nối mới cho thiết bị."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRotatingToken = false,
                                showRotateTokenConfirm = false,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    // Remove / Unbind Device (DELETE /devices/{deviceId})
    fun toggleDeleteDeviceConfirm(show: Boolean) {
        _uiState.update { it.copy(showDeleteDeviceConfirm = show) }
    }

    fun confirmDeleteDevice() {
        if (!_uiState.value.canControlSecurityAndManage || _uiState.value.isDeletingDevice) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingDevice = true) }
            try {
                when (val res = deviceRepository.deleteDevice(deviceId)) {
                    is NetworkResult.Success -> {
                        liveTickerJob?.cancel()
                        _uiState.update {
                            it.copy(
                                isDeletingDevice = false,
                                showDeleteDeviceConfirm = false,
                                isDeleted = true
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isDeletingDevice = false,
                                showDeleteDeviceConfirm = false,
                                snackbarMessage = res.error.userMessage
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    override fun onCleared() {
        liveTickerJob?.cancel()
        loadJob?.cancel()
        super.onCleared()
    }
}
