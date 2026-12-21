package vn.edu.hust.smarthome.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.ServerHealthStatus
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.EnvironmentRepository
import vn.edu.hust.smarthome.ui.components.consumerLabel

data class EditProfileDialogState(
    val isOpen: Boolean = false,
    val fullName: String = "",
    val email: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class ChangePasswordDialogState(
    val isOpen: Boolean = false,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmNewPassword: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false
)

data class ProfileUiState(
    val user: UserProfile? = null,
    val isRefreshingProfile: Boolean = false,
    val profileError: AppError? = null,
    val editProfileDialog: EditProfileDialogState = EditProfileDialogState(),
    val changePasswordDialog: ChangePasswordDialogState = ChangePasswordDialogState(),
    val showLogoutAllConfirm: Boolean = false,
    val isLoggingOut: Boolean = false,
    val healthStatus: ServerHealthStatus? = null,
    val isCheckingHealth: Boolean = false,
    val envFeedbackMessage: String? = null,
    val isEnvFeedbackError: Boolean = false,
    val snackbarMessage: String? = null
)

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val environmentRepository: EnvironmentRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    val endpointSettings: StateFlow<EndpointSettings> = environmentRepository.endpointSettings

    private var healthProbeJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                val user = (state as? SessionState.Authenticated)?.user
                _uiState.update { it.copy(user = user) }
            }
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true, profileError = null) }
            try {
                when (val res = authRepository.refreshProfile()) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isRefreshingProfile = false,
                                user = res.data,
                                profileError = null,
                                snackbarMessage = "Đã cập nhật thông tin tài khoản."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isRefreshingProfile = false,
                                profileError = res.error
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

    // Edit Profile (PATCH /users/me)
    fun openEditProfileDialog() {
        val u = _uiState.value.user ?: return
        _uiState.update {
            it.copy(
                editProfileDialog = EditProfileDialogState(
                    isOpen = true,
                    fullName = u.fullName,
                    email = u.email
                )
            )
        }
    }

    fun closeEditProfileDialog() {
        _uiState.update {
            it.copy(editProfileDialog = EditProfileDialogState(isOpen = false))
        }
    }

    fun updateEditProfileForm(
        transform: (EditProfileDialogState) -> EditProfileDialogState
    ) {
        _uiState.update {
            it.copy(editProfileDialog = transform(it.editProfileDialog))
        }
    }

    fun submitEditProfile() {
        val dlg = _uiState.value.editProfileDialog
        if (dlg.isSubmitting) return

        val trimmedName = dlg.fullName.trim()
        val trimmedEmail = dlg.email.trim()
        val errors = mutableMapOf<String, String>()
        if (trimmedName.isEmpty() || trimmedName.length > 120) {
            errors["full_name"] = "Vui lòng nhập họ và tên (1–120 ký tự)."
        }
        if (trimmedEmail.isEmpty() || trimmedEmail.length > 120 || !EMAIL_REGEX.matches(trimmedEmail)) {
            errors["email"] = "Vui lòng nhập địa chỉ email hợp lệ (tối đa 120 ký tự)."
        }

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    editProfileDialog = dlg.copy(
                        fieldErrors = errors,
                        generalError = null
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    editProfileDialog = dlg.copy(
                        isSubmitting = true,
                        fieldErrors = emptyMap(),
                        generalError = null
                    )
                )
            }
            try {
                when (val res = authRepository.updateMyProfile(fullName = trimmedName, email = trimmedEmail)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                user = res.data,
                                editProfileDialog = EditProfileDialogState(isOpen = false),
                                snackbarMessage = "Đã cập nhật hồ sơ cá nhân."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        val fieldMap = mapProfileFieldErrors(res.error)
                        val showGeneral = shouldShowGeneralError(res.error, fieldMap)
                        _uiState.update {
                            it.copy(
                                editProfileDialog = it.editProfileDialog.copy(
                                    isSubmitting = false,
                                    fieldErrors = fieldMap,
                                    generalError = if (showGeneral) res.error else null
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

    // Change Password
    fun openChangePasswordDialog() {
        _uiState.update {
            it.copy(changePasswordDialog = ChangePasswordDialogState(isOpen = true))
        }
    }

    fun closeChangePasswordDialog() {
        _uiState.update {
            it.copy(changePasswordDialog = ChangePasswordDialogState(isOpen = false))
        }
    }

    fun updateChangePasswordForm(
        transform: (ChangePasswordDialogState) -> ChangePasswordDialogState
    ) {
        _uiState.update {
            it.copy(changePasswordDialog = transform(it.changePasswordDialog))
        }
    }

    fun submitChangePassword() {
        val dlg = _uiState.value.changePasswordDialog
        if (dlg.isSubmitting) return

        val errors = mutableMapOf<String, String>()
        if (dlg.currentPassword.isEmpty()) {
            errors["current_password"] = "Vui lòng nhập mật khẩu hiện tại."
        }
        if (dlg.newPassword.length !in 8..100) {
            errors["new_password"] = "Mật khẩu mới phải từ 8 đến 100 ký tự."
        }
        if (dlg.confirmNewPassword != dlg.newPassword) {
            errors["confirm_new_password"] = "Mật khẩu mới nhập lại không khớp."
        }

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    changePasswordDialog = dlg.copy(
                        fieldErrors = errors,
                        generalError = null
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    changePasswordDialog = dlg.copy(
                        isSubmitting = true,
                        fieldErrors = emptyMap(),
                        generalError = null
                    )
                )
            }
            try {
                when (val res = authRepository.changePassword(dlg.currentPassword, dlg.newPassword)) {
                    is NetworkResult.Success -> {
                        _uiState.update {
                            it.copy(
                                changePasswordDialog = ChangePasswordDialogState(isOpen = false),
                                snackbarMessage = "Đã đổi mật khẩu. Vui lòng đăng nhập lại bằng mật khẩu mới."
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        val fieldMap = mapPasswordFieldErrors(res.error)
                        val showGeneral = shouldShowGeneralError(res.error, fieldMap)
                        _uiState.update {
                            it.copy(
                                changePasswordDialog = it.changePasswordDialog.copy(
                                    isSubmitting = false,
                                    fieldErrors = fieldMap,
                                    generalError = if (showGeneral) res.error else null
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

    // Environment & Health
    fun applyEnvironment(environment: AppEnvironment, customOriginOverride: String?) {
        viewModelScope.launch {
            try {
                val result = environmentRepository.updateEnvironment(environment, customOriginOverride)
                result.fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                healthStatus = null,
                                envFeedbackMessage = "Đã chuyển sang ${environment.consumerLabel().lowercase(Locale.ROOT)}.",
                                isEnvFeedbackError = false
                            )
                        }
                        probeServerHealth()
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                envFeedbackMessage = err.message ?: "Không thể lưu địa chỉ máy chủ.",
                                isEnvFeedbackError = true
                            )
                        }
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun resetEnvironmentDefault() {
        viewModelScope.launch {
            try {
                environmentRepository.resetToDefault()
                _uiState.update {
                    it.copy(
                        healthStatus = null,
                        envFeedbackMessage = "Đã khôi phục cài đặt máy chủ mặc định.",
                        isEnvFeedbackError = false
                    )
                }
                probeServerHealth()
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun probeServerHealth() {
        healthProbeJob?.cancel()
        healthProbeJob = viewModelScope.launch {
            _uiState.update { it.copy(isCheckingHealth = true) }
            try {
                val health = environmentRepository.checkServerHealth()
                _uiState.update {
                    it.copy(
                        healthStatus = health,
                        isCheckingHealth = false
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(isCheckingHealth = false) }
            }
        }
    }

    private fun mapProfileFieldErrors(error: AppError): Map<String, String> {
        if (error !is AppError.ValidationError) return emptyMap()
        val mapped = mutableMapOf<String, String>()
        error.fieldErrors.forEach { (rawKey, msg) ->
            when (rawKey.trim()) {
                "full_name", "fullName" -> mapped["full_name"] = msg
                "email" -> mapped["email"] = msg
            }
        }
        return mapped
    }

    private fun mapPasswordFieldErrors(error: AppError): Map<String, String> {
        if (error !is AppError.ValidationError) return emptyMap()
        val mapped = mutableMapOf<String, String>()
        error.fieldErrors.forEach { (rawKey, msg) ->
            when (rawKey.trim()) {
                "current_password", "currentPassword" -> mapped["current_password"] = msg
                "new_password", "newPassword" -> mapped["new_password"] = msg
                "confirm_new_password", "confirmNewPassword" -> mapped["confirm_new_password"] = msg
            }
        }
        return mapped
    }

    private fun shouldShowGeneralError(
        error: AppError,
        mappedFields: Map<String, String>
    ): Boolean {
        if (error !is AppError.ValidationError || mappedFields.isEmpty()) return true
        return mappedFields.size < error.fieldErrors.size
    }

    // Logout
    fun toggleLogoutAllConfirm(show: Boolean) {
        _uiState.update { it.copy(showLogoutAllConfirm = show) }
    }

    fun logoutCurrentSession() {
        performLogout(logoutAll = false)
    }

    fun logoutAllDevices() {
        _uiState.update { it.copy(showLogoutAllConfirm = false) }
        performLogout(logoutAll = true)
    }

    private fun performLogout(logoutAll: Boolean) {
        if (_uiState.value.isLoggingOut) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingOut = true) }
            try {
                authRepository.logout(logoutAll = logoutAll)
                _uiState.update { it.copy(isLoggingOut = false) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoggingOut = false) }
            }
        }
    }

    companion object {
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
