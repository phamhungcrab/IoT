package vn.edu.hust.smarthome.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.normalizeOriginUrl
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.SessionTokenStore
import vn.edu.hust.smarthome.data.local.resolveSelectedHomeId
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeUserApi
import vn.edu.hust.smarthome.data.remote.dto.ChangePasswordRequestDto
import vn.edu.hust.smarthome.data.remote.dto.LoginRequestDto
import vn.edu.hust.smarthome.data.remote.dto.LogoutRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RegisterRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateMyProfileRequestDto
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.UserSummary
import vn.edu.hust.smarthome.domain.repository.AuthRepository

class AuthRepositoryImpl(
    private val authApi: SmartHomeAuthApi,
    private val tokenStore: SessionTokenStore,
    private val activeOriginProvider: () -> String = { AppEnvironment.PRODUCTION.defaultOriginUrl },
    private val onClearSessionArtifacts: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val userApi: SmartHomeUserApi? = null,
    private val fcmTokenProvider: () -> String? = { null }
) : AuthRepository {

    private val persistenceScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val initMutex = Mutex()
    @Volatile
    private var hasInitialized = false

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Initializing)
    override val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    override suspend fun initializeSession() = withContext(ioDispatcher) {
        initMutex.withLock {
            if (hasInitialized && _sessionState.value !is SessionState.Initializing) {
                return@withLock
            }
            val stored = tokenStore.readSession()
            if (stored == null) {
                hasInitialized = true
                _sessionState.value = SessionState.Unauthenticated(expiryReason = null)
                return@withLock
            }

            val currentOrigin = normalizeOriginUrl(activeOriginProvider())
            if (stored.originUrl.isNotBlank() && normalizeOriginUrl(stored.originUrl) != currentOrigin) {
                tokenStore.clear()
                onClearSessionArtifacts()
                hasInitialized = true
                _sessionState.value = SessionState.Unauthenticated(
                    expiryReason = ORIGIN_SWITCHED_MESSAGE
                )
                return@withLock
            }

            val cachedUser = stored.toUserProfile()
            val cachedHomeId = resolveSelectedHomeId(
                user = cachedUser,
                candidateHomeId = stored.selectedHomeId,
                preserveAdminAllHomes = stored.selectedHomeId == null
            )
            if (stored.originUrl.isBlank() && currentOrigin.isNotBlank()) {
                val remainingSecs = (stored.expiresAtEpochSeconds - (System.currentTimeMillis() / 1000L)).coerceAtLeast(60L)
                tokenStore.saveTokensAndUser(
                    accessToken = stored.accessToken,
                    refreshToken = stored.refreshToken,
                    expiresInSeconds = remainingSecs,
                    user = cachedUser,
                    selectedHomeId = cachedHomeId,
                    originUrl = currentOrigin
                )
            }

            _sessionState.value = SessionState.Authenticated(
                user = cachedUser,
                selectedHomeId = cachedHomeId
            )
            hasInitialized = true

            // Verify session against GET /auth/me (TokenAuthenticator rotates access token if needed)
            val meResult = refreshProfileInternal()
            if (meResult is NetworkResult.Error && meResult.error is AppError.Unauthorized) {
                handleSessionExpired(meResult.error.userMessage)
            }
        }
    }

    override suspend fun login(
        usernameOrEmail: String,
        password: String
    ): NetworkResult<UserProfile> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            isLoginRequest = true,
            call = {
                authApi.login(
                    LoginRequestDto(
                        usernameOrEmail = usernameOrEmail.trim(),
                        password = password
                    )
                )
            },
            mapper = { tokenDto ->
                val user = tokenDto.user.toDomain()
                val homeId = resolveSelectedHomeId(user, null)
                tokenStore.saveTokensAndUser(
                    accessToken = tokenDto.accessToken,
                    refreshToken = tokenDto.refreshToken,
                    expiresInSeconds = tokenDto.expiresInSeconds,
                    user = user,
                    selectedHomeId = homeId,
                    originUrl = normalizeOriginUrl(activeOriginProvider())
                )
                hasInitialized = true
                _sessionState.value = SessionState.Authenticated(
                    user = user,
                    selectedHomeId = homeId
                )
                user
            }
        )
    }

    override suspend fun register(
        username: String,
        email: String,
        password: String,
        fullName: String
    ): NetworkResult<UserProfile> = withContext(ioDispatcher) {
        ApiErrorMapper.executeWrapped(
            isLoginRequest = false,
            call = {
                authApi.register(
                    RegisterRequestDto(
                        username = username.trim(),
                        email = email.trim(),
                        password = password,
                        fullName = fullName.trim()
                    )
                )
            },
            mapper = { tokenDto ->
                val user = tokenDto.user.toDomain()
                val homeId = resolveSelectedHomeId(user, null)
                tokenStore.saveTokensAndUser(
                    accessToken = tokenDto.accessToken,
                    refreshToken = tokenDto.refreshToken,
                    expiresInSeconds = tokenDto.expiresInSeconds,
                    user = user,
                    selectedHomeId = homeId,
                    originUrl = normalizeOriginUrl(activeOriginProvider())
                )
                hasInitialized = true
                _sessionState.value = SessionState.Authenticated(
                    user = user,
                    selectedHomeId = homeId
                )
                user
            }
        )
    }

    override suspend fun refreshProfile(): NetworkResult<UserProfile> = withContext(ioDispatcher) {
        refreshProfileInternal()
    }

    override suspend fun updateMyProfile(
        fullName: String?,
        email: String?
    ): NetworkResult<UserProfile> = withContext(ioDispatcher) {
        val api = userApi ?: return@withContext NetworkResult.Error(
            error = AppError.Unknown("Dịch vụ hồ sơ người dùng chưa được khởi tạo."),
            canRetry = false
        )
        ApiErrorMapper.executeWrapped(
            isLoginRequest = false,
            onUnauthorizedSession = { reason -> handleSessionExpired(reason) },
            call = {
                api.updateMyProfile(
                    UpdateMyProfileRequestDto(
                        email = email?.trim()?.takeIf { it.isNotEmpty() },
                        fullName = fullName?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            },
            mapper = { userDto ->
                val user = userDto.toDomain()
                val authState = _sessionState.value as? SessionState.Authenticated
                val currentSelected = if (authState != null) {
                    authState.selectedHomeId
                } else {
                    tokenStore.readSession()?.selectedHomeId
                }
                val resolvedHomeId = resolveSelectedHomeId(
                    user = user,
                    candidateHomeId = currentSelected,
                    preserveAdminAllHomes = currentSelected == null
                )
                tokenStore.updateUserAndSelectedHome(user, resolvedHomeId)
                _sessionState.value = SessionState.Authenticated(
                    user = user,
                    selectedHomeId = resolvedHomeId
                )
                user
            }
        )
    }

    override suspend fun lookupUser(identifier: String): NetworkResult<UserSummary> = withContext(ioDispatcher) {
        val api = userApi ?: return@withContext NetworkResult.Error(
            error = AppError.Unknown("Dịch vụ tra cứu người dùng chưa được khởi tạo."),
            canRetry = false
        )
        ApiErrorMapper.executeWrapped(
            isLoginRequest = false,
            onUnauthorizedSession = { reason -> handleSessionExpired(reason) },
            call = { api.lookupUser(identifier = identifier.trim()) },
            mapper = { it.toDomain() }
        )
    }

    private suspend fun refreshProfileInternal(): NetworkResult<UserProfile> {
        return ApiErrorMapper.executeWrapped(
            isLoginRequest = false,
            onUnauthorizedSession = { reason ->
                handleSessionExpired(reason)
            },
            call = { authApi.getMe() },
            mapper = { userDto ->
                val user = userDto.toDomain()
                val authState = _sessionState.value as? SessionState.Authenticated
                val currentSelected = if (authState != null) {
                    authState.selectedHomeId
                } else {
                    tokenStore.readSession()?.selectedHomeId
                }
                val resolvedHomeId = resolveSelectedHomeId(
                    user = user,
                    candidateHomeId = currentSelected,
                    preserveAdminAllHomes = currentSelected == null
                )
                tokenStore.updateUserAndSelectedHome(user, resolvedHomeId)
                _sessionState.value = SessionState.Authenticated(
                    user = user,
                    selectedHomeId = resolvedHomeId
                )
                user
            }
        )
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): NetworkResult<Unit> = withContext(ioDispatcher) {
        val result = ApiErrorMapper.executeVoidWrapped(
            isLoginRequest = false,
            onUnauthorizedSession = { reason -> handleSessionExpired(reason) },
            call = {
                authApi.changePassword(
                    ChangePasswordRequestDto(
                        currentPassword = currentPassword,
                        newPassword = newPassword
                    )
                )
            }
        )
        if (result is NetworkResult.Success) {
            // Backend revokes all refresh tokens upon PUT /auth/change-password
            tokenStore.clear()
            onClearSessionArtifacts()
            _sessionState.value = SessionState.Unauthenticated(
                expiryReason = "Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới."
            )
        }
        result
    }

    override suspend fun logout(logoutAll: Boolean): NetworkResult<Unit> = withContext(ioDispatcher) {
        val refreshToken = tokenStore.currentRefreshToken()
        try {
            if (tokenStore.currentAccessToken() != null) {
                authApi.logout(
                    LogoutRequestDto(
                        refreshToken = refreshToken,
                        logoutAll = logoutAll,
                        fcmToken = fcmTokenProvider()?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Best-effort remote revocation: local Keystore credentials MUST always be cleared
        } finally {
            tokenStore.clear()
            onClearSessionArtifacts()
            hasInitialized = true
            _sessionState.value = SessionState.Unauthenticated(expiryReason = null)
        }
        NetworkResult.Success(Unit)
    }

    override fun selectHome(homeId: Long?) {
        val current = _sessionState.value as? SessionState.Authenticated ?: return
        val resolved = if (homeId == null) {
            null
        } else if (current.user.homes.any { it.homeId == homeId } || current.user.isSystemAdmin) {
            homeId
        } else {
            current.selectedHomeId
        }
        _sessionState.value = current.copy(selectedHomeId = resolved)
        persistenceScope.launch {
            tokenStore.updateSelectedHome(resolved)
        }
    }

    override fun clearExpiryNotice() {
        val current = _sessionState.value
        if (current is SessionState.Unauthenticated && current.expiryReason != null) {
            _sessionState.value = SessionState.Unauthenticated(expiryReason = null)
        }
    }

    fun handleTokensRotated(updatedUser: UserProfile) {
        val authState = _sessionState.value as? SessionState.Authenticated
        val currentHome = if (authState != null) {
            authState.selectedHomeId
        } else {
            tokenStore.readSession()?.selectedHomeId
        }
        val resolvedHome = resolveSelectedHomeId(
            user = updatedUser,
            candidateHomeId = currentHome,
            preserveAdminAllHomes = currentHome == null
        )
        _sessionState.value = SessionState.Authenticated(
            user = updatedUser,
            selectedHomeId = resolvedHome
        )
    }

    fun handleSessionExpired(reason: String) {
        tokenStore.clear()
        onClearSessionArtifacts()
        hasInitialized = true
        val existing = _sessionState.value
        if (existing is SessionState.Unauthenticated && !existing.expiryReason.isNullOrBlank()) {
            return
        }
        _sessionState.value = SessionState.Unauthenticated(expiryReason = reason)
    }

    fun handleOriginChanged() {
        tokenStore.clear()
        onClearSessionArtifacts()
        hasInitialized = true
        _sessionState.value = SessionState.Unauthenticated(
            expiryReason = ORIGIN_SWITCHED_MESSAGE
        )
    }

    companion object {
        const val ORIGIN_SWITCHED_MESSAGE = "Đã thay đổi địa chỉ máy chủ. Vui lòng đăng nhập lại."
    }
}
