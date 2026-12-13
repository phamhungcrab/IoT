package vn.edu.hust.smarthome.data.remote.api

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.AuthTokenResponseDto
import vn.edu.hust.smarthome.data.remote.dto.ChangePasswordRequestDto
import vn.edu.hust.smarthome.data.remote.dto.LoginRequestDto
import vn.edu.hust.smarthome.data.remote.dto.LogoutRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RefreshTokenRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RegisterRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto

interface SmartHomeAuthApi {
    @POST("auth/register")
    suspend fun register(
        @Body request: RegisterRequestDto
    ): Response<ApiResponseDto<AuthTokenResponseDto>>

    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequestDto
    ): Response<ApiResponseDto<AuthTokenResponseDto>>

    @POST("auth/refresh")
    suspend fun refresh(
        @Body request: RefreshTokenRequestDto
    ): Response<ApiResponseDto<AuthTokenResponseDto>>

    @POST("auth/logout")
    suspend fun logout(
        @Body request: LogoutRequestDto
    ): Response<ApiResponseDto<JsonElement>>

    @GET("auth/me")
    suspend fun getMe(): Response<ApiResponseDto<UserProfileResponseDto>>

    @PUT("auth/change-password")
    suspend fun changePassword(
        @Body request: ChangePasswordRequestDto
    ): Response<ApiResponseDto<JsonElement>>
}
