package vn.edu.hust.smarthome.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `POST /smarthome/api/v1/users/me/fcm-tokens` request body. */
@Serializable
data class RegisterFcmTokenRequestDto(
    val token: String,
    val platform: String,
    @SerialName("device_identifier")
    val deviceIdentifier: String? = null,
    @SerialName("device_name")
    val deviceName: String? = null
)

/** `POST /smarthome/api/v1/users/me/fcm-tokens/unregister` request body. */
@Serializable
data class UnregisterFcmTokenRequestDto(
    val token: String
)

/** Response payload returned by `FcmTokenController`. */
@Serializable
data class FcmTokenResponseDto(
    val id: Long = 0L,
    val platform: String = "ANDROID",
    @SerialName("device_identifier")
    val deviceIdentifier: String? = null,
    @SerialName("device_name")
    val deviceName: String? = null,
    @SerialName("token_preview")
    val tokenPreview: String? = null,
    @SerialName("is_active")
    val isActive: Boolean = true,
    @SerialName("last_used_at")
    val lastUsedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null
)
