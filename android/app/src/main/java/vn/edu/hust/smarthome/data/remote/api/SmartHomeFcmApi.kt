package vn.edu.hust.smarthome.data.remote.api

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.FcmTokenResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RegisterFcmTokenRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UnregisterFcmTokenRequestDto

/**
 * Matches Backend `FcmTokenController` (`/smarthome/api/v1/users/me/fcm-tokens`) 1:1.
 */
interface SmartHomeFcmApi {
    @POST("users/me/fcm-tokens")
    suspend fun registerToken(
        @Body request: RegisterFcmTokenRequestDto
    ): Response<ApiResponseDto<FcmTokenResponseDto>>

    @GET("users/me/fcm-tokens")
    suspend fun listMyTokens(): Response<ApiResponseDto<List<FcmTokenResponseDto>>>

    @POST("users/me/fcm-tokens/unregister")
    suspend fun unregisterToken(
        @Body request: UnregisterFcmTokenRequestDto
    ): Response<ApiResponseDto<JsonElement>>

    @DELETE("users/me/fcm-tokens/{tokenId}")
    suspend fun unregisterTokenById(
        @Path("tokenId") tokenId: Long
    ): Response<ApiResponseDto<JsonElement>>
}
