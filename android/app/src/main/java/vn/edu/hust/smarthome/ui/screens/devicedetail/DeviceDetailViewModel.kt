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
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.PatchDeviceInput
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.domain.model.UpdateDeviceInput
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.DeviceRepository

data class EditDeviceDialogState(
    val isOpen: Boolean = false,
    val name: String = "",
    val tbDeviceId: String = "",
    val tbDeviceName: String = "",
    val deviceType: DeviceType = DeviceType.ENVIRONMENT,
    val roomIdText: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class PatchRoomDialogState(
    val isOpen: Boolean = false,
    val roomIdText: String = "",
    val unassignedChecked: Boolean = false,
    val fieldError: String? = null,
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class DeleteConfirmDialogState(
    val isOpen: Boolean = false,
    val error: AppError? = null,
    val isDeleting: Boolean = false
)

data class DeviceDetailUiState(
    val deviceId: String,
    val user: UserProfile? = null,
    val device: SmartDevice? = null,
    val isLoading: Boolean = true,
    val autoPollEnabled: Boolean = false,
    val error: AppError? = null,
    val canRetry: Boolean = true,
    val editDialog: EditDeviceDialogState = EditDeviceDialogState(),
    val patchRoomDialog: PatchRoomDialogState = PatchRoomDialogState(),
    val deleteDialog: DeleteConfirmDialogState = DeleteConfirmDialogState(),
    val isDeleted: Boolean = false,
    val snackbarMessage: String? = null
) {
    val canEditOrPatch: Boolean
        get() {
            val d = device ?: return false
            return user?.canCreateOrEditDevice(d.homeId) == true
        }

    val canDelete: Boolean
        get() {
            val d = device ?: return false
            return user?.canDeleteDevice(d.homeId) == true
        }
}

class DeviceDetailViewModel(
    private val deviceId: String,
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    private val onDeviceMutated: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceDetailUiState(deviceId = deviceId))
    val uiState: StateFlow<DeviceDetailUiState> = _uiState.asStateFlow()

    val sessionSamples: StateFlow<List<TelemetrySamplePoint>> =
        deviceRepository.observeSessionSamples(deviceId)

    private var autoPollJob: Job? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                val user = (state as? SessionState.Authenticated)?.user
                _uiState.update { it.copy(user = user) }
            }
        }
        refreshDeviceDetail(silent = false)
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
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                device = res.data,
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

    fun toggleAutoPoll(enabled: Boolean) {
        _uiState.update { it.copy(autoPollEnabled = enabled) }
        if (enabled) {
            autoPollJob?.cancel()
            autoPollJob = viewModelScope.launch {
                while (isActive && _uiState.value.autoPollEnabled) {
                    delay(5_000L)
                    if (_uiState.value.autoPollEnabled) {
                        refreshDeviceDetail(silent = true)
                    }
                }
            }
        } else {
            autoPollJob?.cancel()
            autoPollJob = null
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // PUT /devices/{deviceId}
    fun openEditDialog() {
        val d = _uiState.value.device ?: return
        val safeType = if (d.deviceType == DeviceType.SECURITY) {
            DeviceType.SECURITY
        } else {
            DeviceType.ENVIRONMENT
        }
        _uiState.update {
            it.copy(
                editDialog = EditDeviceDialogState(
                    isOpen = true,
                    name = d.name,
                    tbDeviceId = d.tbDeviceId,
                    tbDeviceName = d.tbDeviceName,
                    deviceType = safeType,
                    roomIdText = d.roomId?.toString().orEmpty()
                )
            )
        }
    }

    fun closeEditDialog() {
        _uiState.update { it.copy(editDialog = EditDeviceDialogState(isOpen = false)) }
    }

    fun updateEditForm(transform: (EditDeviceDialogState) -> EditDeviceDialogState) {
        _uiState.update { it.copy(editDialog = transform(it.editDialog)) }
    }

    fun submitEditDevice() {
        val form = _uiState.value.editDialog
        if (form.isSubmitting) return

        val errors = mutableMapOf<String, String>()
        val nameTrim = form.name.trim()
        val tbIdTrim = form.tbDeviceId.trim()
        val tbNameTrim = form.tbDeviceName.trim()
        val roomStr = form.roomIdText.trim()
        val roomIdVal = if (roomStr.isEmpty()) null else roomStr.toLongOrNull()

        if (nameTrim.isEmpty() || nameTrim.length > 120) {
            errors["name"] = "Vui lòng nhập tên thiết bị (1–120 ký tự)."
        }
        if (tbIdTrim.isEmpty() || tbIdTrim.length > 64) {
            errors["tb_device_id"] = "Vui lòng nhập mã liên kết thiết bị (1–64 ký tự)."
        }
        if (tbNameTrim.isEmpty() || tbNameTrim.length > 100) {
            errors["tb_device_name"] = "Vui lòng nhập tên liên kết (1–100 ký tự)."
        }
        if (roomStr.isNotEmpty() && (roomIdVal == null || roomIdVal <= 0L)) {
            errors["room_id"] = "Mã phòng phải là số dương (hoặc để trống)."
        }

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(editDialog = form.copy(fieldErrors = errors, generalError = null))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    editDialog = form.copy(
                        isSubmitting = true,
                        fieldErrors = emptyMap(),
                        generalError = null
                    )
                )
            }
            try {
                val input = UpdateDeviceInput(
                    name = nameTrim,
                    tbDeviceId = tbIdTrim,
                    tbDeviceName = tbNameTrim,
                    deviceType = form.deviceType,
                    roomId = roomIdVal
                )
                when (val res = deviceRepository.updateDevice(deviceId, input)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                device = res.data,
                                editDialog = EditDeviceDialogState(isOpen = false),
                                snackbarMessage = "Đã lưu thay đổi thông tin thiết bị."
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        val fieldMap = (res.error as? AppError.ValidationError)?.fieldErrors.orEmpty()
                        _uiState.update {
                            it.copy(
                                editDialog = it.editDialog.copy(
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

    // Room Assignment Dialog
    fun openPatchRoomDialog() {
        val d = _uiState.value.device ?: return
        _uiState.update {
            it.copy(
                patchRoomDialog = PatchRoomDialogState(
                    isOpen = true,
                    roomIdText = d.roomId?.toString().orEmpty(),
                    unassignedChecked = d.roomId == null
                )
            )
        }
    }

    fun closePatchRoomDialog() {
        _uiState.update { it.copy(patchRoomDialog = PatchRoomDialogState(isOpen = false)) }
    }

    fun updatePatchRoomText(text: String) {
        _uiState.update {
            it.copy(
                patchRoomDialog = it.patchRoomDialog.copy(
                    roomIdText = text,
                    unassignedChecked = false,
                    fieldError = null,
                    generalError = null
                )
            )
        }
    }

    fun togglePatchRoomUnassigned(unassigned: Boolean) {
        _uiState.update {
            it.copy(
                patchRoomDialog = it.patchRoomDialog.copy(
                    unassignedChecked = unassigned,
                    fieldError = null,
                    generalError = null
                )
            )
        }
    }

    fun submitRoomChange() {
        if (_uiState.value.patchRoomDialog.unassignedChecked) {
            submitClearRoom()
        } else {
            submitReassignRoom()
        }
    }

    fun submitReassignRoom() {
        val dlg = _uiState.value.patchRoomDialog
        if (dlg.isSubmitting) return

        val roomIdVal = dlg.roomIdText.trim().toLongOrNull()
        if (roomIdVal == null || roomIdVal <= 0L) {
            _uiState.update {
                it.copy(
                    patchRoomDialog = dlg.copy(
                        fieldError = "Vui lòng nhập mã phòng là số dương hoặc chọn \"Chưa xếp vào phòng nào\"."
                    )
                )
            }
            return
        }

        executePatchRoom(
            PatchDeviceInput(roomId = roomIdVal, clearRoom = false),
            successMsg = "Đã chuyển phòng cho thiết bị."
        )
    }

    fun submitClearRoom() {
        val dlg = _uiState.value.patchRoomDialog
        if (dlg.isSubmitting) return
        executePatchRoom(
            PatchDeviceInput(roomId = null, clearRoom = true),
            successMsg = "Đã chuyển thiết bị về trạng thái chưa xếp phòng."
        )
    }

    private fun executePatchRoom(input: PatchDeviceInput, successMsg: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    patchRoomDialog = it.patchRoomDialog.copy(
                        isSubmitting = true,
                        fieldError = null,
                        generalError = null
                    )
                )
            }
            try {
                when (val res = deviceRepository.patchDevice(deviceId, input)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                device = res.data,
                                patchRoomDialog = PatchRoomDialogState(isOpen = false),
                                snackbarMessage = successMsg
                            )
                        }
                        onDeviceMutated()
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                patchRoomDialog = it.patchRoomDialog.copy(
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

    // DELETE /devices/{deviceId}
    fun openDeleteDialog() {
        _uiState.update {
            it.copy(deleteDialog = DeleteConfirmDialogState(isOpen = true))
        }
    }

    fun closeDeleteDialog() {
        _uiState.update {
            it.copy(deleteDialog = DeleteConfirmDialogState(isOpen = false))
        }
    }

    fun confirmDeleteDevice() {
        val dlg = _uiState.value.deleteDialog
        if (dlg.isDeleting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(deleteDialog = dlg.copy(isDeleting = true, error = null))
            }
            try {
                when (val res = deviceRepository.deleteDevice(deviceId)) {
                    is NetworkResult.Success -> {
                        stopAutoPoll()
                        onDeviceMutated()
                        _uiState.update {
                            it.copy(
                                deleteDialog = DeleteConfirmDialogState(isOpen = false),
                                isDeleted = true
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                deleteDialog = it.deleteDialog.copy(
                                    isDeleting = false,
                                    error = res.error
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

    private fun stopAutoPoll() {
        autoPollJob?.cancel()
        autoPollJob = null
    }

    override fun onCleared() {
        stopAutoPoll()
        loadJob?.cancel()
        super.onCleared()
    }
}
