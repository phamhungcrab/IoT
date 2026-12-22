package vn.edu.hust.smarthome.data.repository

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.FcmTokenLocalStore
import vn.edu.hust.smarthome.data.remote.api.SmartHomeFcmApi
import vn.edu.hust.smarthome.data.remote.dto.RegisterFcmTokenRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UnregisterFcmTokenRequestDto
import vn.edu.hust.smarthome.data.remote.error.ApiErrorMapper
import vn.edu.hust.smarthome.domain.repository.FcmPushSyncState
import vn.edu.hust.smarthome.domain.repository.FcmRepository

/**
 * Coordinates Firebase Cloud Messaging token retrieval and Backend registration/unregistration
 * (`/users/me/fcm-tokens` & `/users/me/fcm-tokens/unregister`).
 *
 * Gracefully degrades to [FcmPushSyncState.UNAVAILABLE] when Firebase is not configured
 * (e.g., JVM unit tests or builds without `google-services.json`).
 */
class FcmRepositoryImpl(
    private val fcmApi: SmartHomeFcmApi,
    private val localStore: FcmTokenLocalStore,
    private val onUnauthorizedSession: (String) -> Unit,
    private val tokenFetcher: suspend () -> String?,
    private val deviceNameProvider: () -> String = { defaultAndroidDeviceName() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : FcmRepository {

    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow(FcmPushSyncState.IDLE)
    override val syncState: StateFlow<FcmPushSyncState> = _syncState.asStateFlow()

    override fun currentCachedToken(): String? = localStore.currentToken()

    override suspend fun registerCurrentToken(
        userId: Long,
        activeOriginUrl: String,
        force: Boolean
    ): NetworkResult<Unit> = withContext(ioDispatcher) {
        syncMutex.withLock {
            val token = try {
                tokenFetcher()?.trim()?.takeIf { it.isNotEmpty() }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "FCM token retrieval failed: ${t.javaClass.simpleName}")
                localStore.currentToken()
            }

            if (token == null) {
                _syncState.value = FcmPushSyncState.UNAVAILABLE
                return@withLock NetworkResult.Error(
                    error = AppError.ValidationError("Chưa lấy được mã thông báo đẩy trên thiết bị này."),
                    canRetry = true
                )
            }

            localStore.saveToken(token)
            val signature = buildSyncSignature(userId, activeOriginUrl, token)
            if (!force && localStore.lastSyncedSignature() == signature) {
                _syncState.value = FcmPushSyncState.REGISTERED
                return@withLock NetworkResult.Success(Unit)
            }

            _syncState.value = FcmPushSyncState.SYNCING
            val deviceIdentifier = localStore.getOrCreateDeviceIdentifier().take(128)
            val deviceName = deviceNameProvider().trim().take(120).ifEmpty { "Android" }

            val result = ApiErrorMapper.executeWrapped(
                onUnauthorizedSession = onUnauthorizedSession,
                call = {
                    fcmApi.registerToken(
                        RegisterFcmTokenRequestDto(
                            token = token,
                            platform = "ANDROID",
                            deviceIdentifier = deviceIdentifier,
                            deviceName = deviceName
                        )
                    )
                },
                mapper = { Unit }
            )

            when (result) {
                is NetworkResult.Success -> {
                    localStore.markSynced(signature)
                    _syncState.value = FcmPushSyncState.REGISTERED
                }
                is NetworkResult.Error -> {
                    _syncState.value = FcmPushSyncState.ERROR
                }
            }
            result
        }
    }

    override suspend fun handleTokenRefreshed(
        newToken: String,
        userId: Long?,
        activeOriginUrl: String,
        shouldRegisterWithBackend: Boolean
    ) {
        val clean = newToken.trim()
        if (clean.isEmpty()) return
        localStore.saveToken(clean)
        localStore.clearSyncedState()
        if (shouldRegisterWithBackend && userId != null) {
            registerCurrentToken(
                userId = userId,
                activeOriginUrl = activeOriginUrl,
                force = true
            )
        }
    }

    override suspend fun unregisterCurrentToken(): NetworkResult<Unit> = withContext(ioDispatcher) {
        syncMutex.withLock {
            val token = localStore.currentToken()
            localStore.clearSyncedState()
            if (token.isNullOrBlank()) {
                _syncState.value = FcmPushSyncState.UNREGISTERED
                return@withLock NetworkResult.Success(Unit)
            }

            val result = ApiErrorMapper.executeVoidWrapped(
                onUnauthorizedSession = onUnauthorizedSession,
                call = {
                    fcmApi.unregisterToken(UnregisterFcmTokenRequestDto(token = token))
                }
            )
            _syncState.value = FcmPushSyncState.UNREGISTERED
            result
        }
    }

    override fun resetSyncState() {
        localStore.clearSyncedState()
        _syncState.value = FcmPushSyncState.IDLE
    }

    private fun buildSyncSignature(userId: Long, originUrl: String, token: String): String =
        "$userId|$originUrl|${token.hashCode()}|${token.length}"

    companion object {
        private const val TAG = "SmartHomeFcm"

        fun createFirebaseTokenFetcher(context: Context): suspend () -> String? {
            val appContext = context.applicationContext
            return {
                val initialized = runCatching {
                    FirebaseApp.getApps(appContext).isNotEmpty() || FirebaseApp.initializeApp(appContext) != null
                }.getOrDefault(false)
                if (!initialized) {
                    null
                } else {
                    suspendCancellableCoroutine { cont ->
                        runCatching {
                            FirebaseMessaging.getInstance().token
                                .addOnCompleteListener { task ->
                                    if (!cont.isActive) return@addOnCompleteListener
                                    if (task.isSuccessful) {
                                        cont.resume(task.result)
                                    } else {
                                        Log.w(TAG, "FirebaseMessaging token task failed: ${task.exception?.javaClass?.simpleName}")
                                        cont.resume(null)
                                    }
                                }
                        }.onFailure { ex ->
                            Log.w(TAG, "FirebaseMessaging unavailable: ${ex.javaClass.simpleName}")
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
        }

        fun defaultAndroidDeviceName(): String {
            val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            val model = Build.MODEL.orEmpty().trim()
            val combined = when {
                model.isEmpty() -> manufacturer
                manufacturer.isEmpty() -> model
                model.startsWith(manufacturer, ignoreCase = true) -> model
                else -> "$manufacturer $model"
            }
            return combined.ifBlank { "Android" }.take(120)
        }
    }
}
