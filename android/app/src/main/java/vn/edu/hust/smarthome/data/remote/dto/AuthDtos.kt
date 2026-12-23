package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequestDto(
    val username: String,
    val email: String,
    val password: String,
    @SerialName("full_name")
    val fullName: String
)

@Serializable
data class LoginRequestDto(
    @SerialName("username_or_email")
    val usernameOrEmail: String,
    val password: String
)

@Serializable
data class RefreshTokenRequestDto(
    @SerialName("refresh_token")
    val refreshToken: String
)

@Serializable
data class LogoutRequestDto(
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    @SerialName("logout_all")
    val logoutAll: Boolean? = null,
    @SerialName("fcm_token")
    val fcmToken: String? = null
)

@Serializable
data class ChangePasswordRequestDto(
    @SerialName("current_password")
    val currentPassword: String,
    @SerialName("new_password")
    val newPassword: String
)

@Serializable
data class HomeMembershipDto(
    @SerialName("home_id")
    val homeId: Long,
    @SerialName("home_name")
    val homeName: String = "",
    @SerialName("home_role")
    val homeRole: String = "UNKNOWN"
)

@Serializable
data class UserProfileResponseDto(
    val id: Long,
    val username: String,
    val email: String = "",
    @SerialName("full_name")
    val fullName: String = "",
    @SerialName("system_role")
    val systemRole: String = "ROLE_USER",
    @SerialName("is_active")
    val isActive: Boolean = true,
    @SerialName("created_at")
    val createdAt: String? = null,
    val homes: List<HomeMembershipDto> = emptyList()
)

@Serializable
data class AuthTokenResponseDto(
    @SerialName("token_type")
    val tokenType: String = "Bearer",
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("refresh_token")
    val refreshToken: String,
    @SerialName("expires_in_seconds")
    val expiresInSeconds: Long = 900L,
    val user: UserProfileResponseDto
)
