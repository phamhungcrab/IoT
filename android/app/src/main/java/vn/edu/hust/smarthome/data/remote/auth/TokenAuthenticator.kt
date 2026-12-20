package vn.edu.hust.smarthome.data.remote.auth

import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import vn.edu.hust.smarthome.core.config.canonicalOrigin
import vn.edu.hust.smarthome.data.local.SessionTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RefreshTokenRequestDto
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.domain.model.UserProfile

/**
 * Thread-safe single-flight OkHttp [Authenticator] protecting against backend refresh-token
 * reuse detection (family revocation).
 *
 * When multiple concurrent requests fail with HTTP 401:
 * 1. Only the first thread acquiring [refreshLock] calls POST /smarthome/api/v1/auth/refresh
 *    and atomically persists both the new access_token and the rotated refresh_token.
 * 2. Subsequent threads observe that [SessionTokenStore] now holds a newer access_token than
 *    the one attached to their failed request and immediately retry with the rotated token,
 *    never replaying the spent refresh_token.
 * 3. If refresh is rejected with 401/403, local Keystore tokens are wiped and [onSessionExpired]
 *    transitions the app cleanly back to Login.
 */
class TokenAuthenticator(
    private val tokenStore: SessionTokenStore,
    private val refreshAuthApiProvider: () -> SmartHomeAuthApi,
    private val activeOriginProvider: (() -> String)? = null,
    private val onTokensRotated: (UserProfile) -> Unit = {},
    private val onSessionExpired: (String) -> Unit = {}
) : Authenticator {

    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val requestPath = response.request.url.encodedPath
        val normalizedPath = requestPath.trimEnd('/')
        if (AuthHeaderInterceptor.isPublicAuthExcludedPath(normalizedPath) ||
            normalizedPath.endsWith("/auth/logout")
        ) {
            return null
        }

        if (responseCount(response) >= MAX_AUTH_ATTEMPTS) {
            return null
        }

        val failedBearer = response.request.header("Authorization")
            ?.removePrefix("Bearer")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val requestOrigin = response.request.url.canonicalOrigin()

        synchronized(refreshLock) {
            val latestSession = tokenStore.readSession() ?: return null
            if (!AuthHeaderInterceptor.isSessionOriginPermitted(
                    sessionOrigin = latestSession.originUrl,
                    requestOrigin = requestOrigin,
                    expectedActiveOrigin = activeOriginProvider?.invoke()
                )
            ) {
                return null
            }

            // Another concurrent thread already rotated the token while we waited for refreshLock
            if (latestSession.accessToken.isNotBlank() && latestSession.accessToken != failedBearer) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${latestSession.accessToken}")
                    .build()
            }

            val refreshToken = latestSession.refreshToken.takeIf { it.isNotBlank() }
            if (refreshToken == null) {
                expireSession("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
                return null
            }

            val refreshResponse = try {
                runBlocking {
                    refreshAuthApiProvider().refresh(
                        RefreshTokenRequestDto(refreshToken = refreshToken)
                    )
                }
            } catch (_: Throwable) {
                // Transient IOException/timeout: fail this request without destroying valid refresh token
                return null
            }

            val envelope = refreshResponse.body()
            val tokenData = envelope?.data
            if (refreshResponse.isSuccessful && envelope?.success == true && tokenData != null) {
                val updatedUser = tokenData.user.toDomain()
                tokenStore.saveTokensAndUser(
                    accessToken = tokenData.accessToken,
                    refreshToken = tokenData.refreshToken,
                    expiresInSeconds = tokenData.expiresInSeconds,
                    user = updatedUser,
                    originUrl = latestSession.originUrl.ifBlank { requestOrigin }
                )
                onTokensRotated(updatedUser)

                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${tokenData.accessToken}")
                    .build()
            }

            if (refreshResponse.code() == 401 || refreshResponse.code() == 403) {
                val backendMsg = extractRefreshErrorMessage(refreshResponse.errorBody()?.string(), envelope)
                expireSession(backendMsg ?: "Phiên đăng nhập đã hết hạn hoặc bị thu hồi. Vui lòng đăng nhập lại.")
            }

            return null
        }
    }

    /**
     * Shares [refreshLock] with HTTP 401 authentication so WebSocket STOMP reconnects
     * never race with OkHttp refresh-token rotation (preventing family revocation).
     */
    fun getOrRefreshAccessToken(
        minValiditySeconds: Long = 30L,
        forceRefresh: Boolean = false
    ): String? = synchronized(refreshLock) {
        val latestSession = tokenStore.readSession() ?: return null
        val activeOrigin = activeOriginProvider?.invoke()
        if (!activeOrigin.isNullOrBlank() &&
            !AuthHeaderInterceptor.isSessionOriginPermitted(
                sessionOrigin = latestSession.originUrl,
                requestOrigin = activeOrigin,
                expectedActiveOrigin = activeOrigin
            )
        ) {
            return null
        }

        val nowEpochSeconds = System.currentTimeMillis() / 1000L
        val stillFresh = !forceRefresh &&
            latestSession.accessToken.isNotBlank() &&
            latestSession.expiresAtEpochSeconds > nowEpochSeconds + minValiditySeconds
        if (stillFresh) {
            return latestSession.accessToken
        }

        val refreshToken = latestSession.refreshToken.takeIf { it.isNotBlank() } ?: run {
            expireSession("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
            return null
        }

        val refreshResponse = try {
            runBlocking {
                refreshAuthApiProvider().refresh(
                    RefreshTokenRequestDto(refreshToken = refreshToken)
                )
            }
        } catch (_: Throwable) {
            return if (!forceRefresh) latestSession.accessToken.takeIf { it.isNotBlank() } else null
        }

        val envelope = refreshResponse.body()
        val tokenData = envelope?.data
        if (refreshResponse.isSuccessful && envelope?.success == true && tokenData != null) {
            val updatedUser = tokenData.user.toDomain()
            tokenStore.saveTokensAndUser(
                accessToken = tokenData.accessToken,
                refreshToken = tokenData.refreshToken,
                expiresInSeconds = tokenData.expiresInSeconds,
                user = updatedUser,
                originUrl = latestSession.originUrl.ifBlank { activeOrigin.orEmpty() }
            )
            onTokensRotated(updatedUser)
            return tokenData.accessToken
        }

        if (refreshResponse.code() == 401 || refreshResponse.code() == 403) {
            val backendMsg = extractRefreshErrorMessage(refreshResponse.errorBody()?.string(), envelope)
            expireSession(backendMsg ?: "Phiên đăng nhập đã hết hạn hoặc bị thu hồi. Vui lòng đăng nhập lại.")
            return null
        }

        return if (!forceRefresh) latestSession.accessToken.takeIf { it.isNotBlank() } else null
    }

    private fun expireSession(reason: String) {
        tokenStore.clear()
        onSessionExpired(reason)
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private fun extractRefreshErrorMessage(
        rawErrorBody: String?,
        parsedBody: ApiResponseDto<*>?
    ): String? {
        parsedBody?.error?.takeIf { it.isNotBlank() }?.let { return it }
        if (rawErrorBody.isNullOrBlank()) return null
        return runCatching {
            val serializer = ApiResponseDto.serializer(kotlinx.serialization.json.JsonElement.serializer())
            val errDto = SmartHomeJson.decodeFromString(serializer, rawErrorBody)
            errDto.error ?: errDto.message
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    companion object {
        private const val MAX_AUTH_ATTEMPTS = 2
    }
}
