package vn.edu.hust.smarthome.ui.screens.auth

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
import vn.edu.hust.smarthome.domain.repository.AuthRepository
import vn.edu.hust.smarthome.domain.repository.EnvironmentRepository
import vn.edu.hust.smarthome.ui.components.consumerLabel

enum class AuthTabMode {
    LOGIN,
    REGISTER
}

data class AuthUiState(
    val mode: AuthTabMode = AuthTabMode.LOGIN,
    val loginIdentifier: String = "",
    val loginPassword: String = "",
    val registerUsername: String = "",
    val registerEmail: String = "",
    val registerFullName: String = "",
    val registerPassword: String = "",
    val registerConfirmPassword: String = "",
    val fieldErrors: Map<String, String> = emptyMap(),
    val generalError: AppError? = null,
    val isSubmitting: Boolean = false,
    val showEnvironmentSheet: Boolean = false,
    val healthStatus: ServerHealthStatus? = null,
    val isCheckingHealth: Boolean = false,
    val envFeedbackMessage: String? = null,
    val isEnvFeedbackError: Boolean = false
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val environmentRepository: EnvironmentRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val endpointSettings: StateFlow<EndpointSettings> = environmentRepository.endpointSettings

    private var healthProbeJob: Job? = null
    private var wasAuthenticated = false

    init {
        probeServerHealth()
        viewModelScope.launch {
            authRepository.sessionState.collect { state ->
                when (state) {
                    is SessionState.Authenticated -> {
                        wasAuthenticated = true
                        healthProbeJob?.cancel()
                        healthProbeJob = null
                        _uiState.value = AuthUiState()
                    }
                    is SessionState.Unauthenticated -> {
                        if (wasAuthenticated) {
                            wasAuthenticated = false
                            probeServerHealth()
                        }
                    }
                    is SessionState.Initializing -> Unit
                }
            }
        }
    }

    fun switchMode(mode: AuthTabMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                fieldErrors = emptyMap(),
                generalError = null
            )
        }
    }

    fun updateLoginIdentifier(value: String) {
        _uiState.update {
            it.copy(
                loginIdentifier = value,
                fieldErrors = it.fieldErrors - "username_or_email",
                generalError = null
            )
        }
    }

    fun updateLoginPassword(value: String) {
        _uiState.update {
            it.copy(
                loginPassword = value,
                fieldErrors = it.fieldErrors - "login_password",
                generalError = null
            )
        }
    }

    fun updateRegisterUsername(value: String) {
        _uiState.update {
            it.copy(
                registerUsername = value,
                fieldErrors = it.fieldErrors - "username",
                generalError = null
            )
        }
    }

    fun updateRegisterEmail(value: String) {
        _uiState.update {
            it.copy(
                registerEmail = value,
                fieldErrors = it.fieldErrors - "email",
                generalError = null
            )
        }
    }

    fun updateRegisterFullName(value: String) {
        _uiState.update {
            it.copy(
                registerFullName = value,
                fieldErrors = it.fieldErrors - "full_name",
                generalError = null
            )
        }
    }

    fun updateRegisterPassword(value: String) {
        _uiState.update {
            it.copy(
                registerPassword = value,
                fieldErrors = it.fieldErrors - "password" - "confirm_password",
                generalError = null
            )
        }
    }

    fun updateRegisterConfirmPassword(value: String) {
        _uiState.update {
            it.copy(
                registerConfirmPassword = value,
                fieldErrors = it.fieldErrors - "confirm_password",
                generalError = null
            )
        }
    }

    fun dismissExpiryNotice() {
        authRepository.clearExpiryNotice()
    }

    fun toggleEnvironmentSheet(visible: Boolean) {
        _uiState.update {
            it.copy(
                showEnvironmentSheet = visible,
                envFeedbackMessage = if (visible) it.envFeedbackMessage else null,
                isEnvFeedbackError = if (visible) it.isEnvFeedbackError else false
            )
        }
    }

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
                val status = environmentRepository.checkServerHealth()
                _uiState.update {
                    it.copy(
                        healthStatus = status,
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

    fun submitLogin() {
        val current = _uiState.value
        if (current.isSubmitting) return

        val errors = mutableMapOf<String, String>()
        val identifier = current.loginIdentifier.trim()
        val password = current.loginPassword

        if (identifier.isEmpty()) {
            errors["username_or_email"] = "Vui lòng nhập tên đăng nhập hoặc email."
        }
        if (password.isEmpty()) {
            errors["login_password"] = "Vui lòng nhập mật khẩu."
        }

        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors, generalError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSubmitting = true, fieldErrors = emptyMap(), generalError = null)
            }
            try {
                when (val result = authRepository.login(identifier, password)) {
                    is NetworkResult.Success -> {
                        authRepository.clearExpiryNotice()
                        _uiState.update {
                            it.copy(isSubmitting = false, loginPassword = "")
                        }
                    }
                    is NetworkResult.Error -> {
                        val mappedFields = mapBackendFieldErrors(result.error, isLogin = true)
                        val showGeneral = shouldShowGeneralError(result.error, mappedFields)
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                fieldErrors = mappedFields,
                                generalError = if (showGeneral) result.error else null
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun submitRegister() {
        val current = _uiState.value
        if (current.isSubmitting) return

        val errors = mutableMapOf<String, String>()
        val username = current.registerUsername.trim()
        val email = current.registerEmail.trim()
        val fullName = current.registerFullName.trim()
        val password = current.registerPassword
        val confirm = current.registerConfirmPassword

        if (username.length !in 3..50 || !USERNAME_REGEX.matches(username)) {
            errors["username"] = "Tên đăng nhập dài 3–50 ký tự, chỉ gồm chữ không dấu, số và các ký tự . _ -"
        }
        if (email.isEmpty() || email.length > 120 || !EMAIL_REGEX.matches(email)) {
            errors["email"] = "Vui lòng nhập địa chỉ email hợp lệ (tối đa 120 ký tự)."
        }
        if (fullName.isEmpty() || fullName.length > 120) {
            errors["full_name"] = "Vui lòng nhập họ và tên (1–120 ký tự)."
        }
        if (password.length !in 8..100) {
            errors["password"] = "Mật khẩu phải từ 8 đến 100 ký tự."
        }
        if (confirm != password) {
            errors["confirm_password"] = "Mật khẩu nhập lại không khớp."
        }

        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors, generalError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSubmitting = true, fieldErrors = emptyMap(), generalError = null)
            }
            try {
                when (val result = authRepository.register(username, email, password, fullName)) {
                    is NetworkResult.Success -> {
                        authRepository.clearExpiryNotice()
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                registerPassword = "",
                                registerConfirmPassword = ""
                            )
                        }
                    }
                    is NetworkResult.Error -> {
                        val mappedFields = mapBackendFieldErrors(result.error, isLogin = false)
                        val showGeneral = shouldShowGeneralError(result.error, mappedFields)
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                fieldErrors = mappedFields,
                                generalError = if (showGeneral) result.error else null
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun shouldShowGeneralError(
        error: AppError,
        mappedFields: Map<String, String>
    ): Boolean {
        if (error !is AppError.ValidationError || mappedFields.isEmpty()) return true
        return mappedFields.size < error.fieldErrors.size
    }

    private fun mapBackendFieldErrors(
        error: AppError,
        isLogin: Boolean
    ): Map<String, String> {
        if (error !is AppError.ValidationError) return emptyMap()
        val mapped = mutableMapOf<String, String>()
        error.fieldErrors.forEach { (rawKey, msg) ->
            when (rawKey.trim()) {
                "username_or_email", "usernameOrEmail" -> mapped["username_or_email"] = msg
                "username" -> mapped[if (isLogin) "username_or_email" else "username"] = msg
                "email" -> mapped["email"] = msg
                "full_name", "fullName" -> mapped["full_name"] = msg
                "password" -> mapped[if (isLogin) "login_password" else "password"] = msg
            }
        }
        return mapped
    }

    companion object {
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
