package vn.edu.hust.smarthome.data.remote.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeJoinRequestResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PageResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateMyProfileRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UserSummaryResponseDto

interface SmartHomeUserApi {
    @GET("users/me")
    suspend fun getMyProfile(): Response<ApiResponseDto<UserProfileResponseDto>>

    @PATCH("users/me")
    suspend fun updateMyProfile(
        @Body request: UpdateMyProfileRequestDto
    ): Response<ApiResponseDto<UserProfileResponseDto>>

    @GET("users/lookup")
    suspend fun lookupUser(
        @Query("identifier") identifier: String
    ): Response<ApiResponseDto<UserSummaryResponseDto>>

    @GET("users/me/join-requests")
    suspend fun listMyJoinRequests(
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiResponseDto<PageResponseDto<HomeJoinRequestResponseDto>>>

    @DELETE("users/me/join-requests/{requestId}")
    suspend fun cancelMyJoinRequest(
        @Path("requestId") requestId: Long
    ): Response<ApiResponseDto<HomeJoinRequestResponseDto>>
}
