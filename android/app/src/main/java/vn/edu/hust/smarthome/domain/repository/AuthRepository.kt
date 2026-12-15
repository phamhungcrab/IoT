package vn.edu.hust.smarthome.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.model.UserSummary

interface AuthRepository {
    val sessionState: StateFlow<SessionState>
    suspend fun initializeSession()
    suspend fun login(usernameOrEmail: String, password: String): NetworkResult<UserProfile>
    suspend fun register(username: String, email: String, password: String, fullName: String): NetworkResult<UserProfile>
    suspend fun refreshProfile(): NetworkResult<UserProfile>
    suspend fun updateMyProfile(fullName: String?, email: String?): NetworkResult<UserProfile>
    suspend fun lookupUser(identifier: String): NetworkResult<UserSummary>
    suspend fun changePassword(currentPassword: String, newPassword: String): NetworkResult<Unit>
    suspend fun logout(logoutAll: Boolean = false): NetworkResult<Unit>
    fun selectHome(homeId: Long?)
    fun clearExpiryNotice()
}
