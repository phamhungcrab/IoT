package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.result.NetworkResult

enum class FcmPushSyncState {
    IDLE,
    SYNCING,
    REGISTERED,
    UNREGISTERED,
    UNAVAILABLE,
    ERROR
}

interface FcmRepository {
    val syncState: StateFlow<FcmPushSyncState>
    fun currentCachedToken(): String?
    suspend fun registerCurrentToken(
        userId: Long,
        activeOriginUrl: String,
        force: Boolean = false
    ): NetworkResult<Unit>
    suspend fun handleTokenRefreshed(
        newToken: String,
        userId: Long?,
        activeOriginUrl: String,
        shouldRegisterWithBackend: Boolean
    )
    suspend fun unregisterCurrentToken(): NetworkResult<Unit>
    fun resetSyncState()
}
