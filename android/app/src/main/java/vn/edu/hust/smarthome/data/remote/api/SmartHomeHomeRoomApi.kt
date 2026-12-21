package vn.edu.hust.smarthome.data.remote.api

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import vn.edu.hust.smarthome.data.remote.dto.AddHomeMemberRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.CreateHomeRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateJoinRequestByCodeRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateJoinRequestDto
import vn.edu.hust.smarthome.data.remote.dto.CreateRoomRequestDto
import vn.edu.hust.smarthome.data.remote.dto.HomeJoinRequestResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeLookupResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeMemberResponseDto
import vn.edu.hust.smarthome.data.remote.dto.HomeResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PageResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PatchRoomRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ReviewJoinRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RoomResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateHomeMemberRoleRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateHomeRequestDto

interface SmartHomeHomeRoomApi {
    @GET("homes")
    suspend fun listHomes(
        @Query("keyword") keyword: String? = null,
        @Query("admin_user_id") adminUserId: Long? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiResponseDto<PageResponseDto<HomeResponseDto>>>

    @POST("homes")
    suspend fun createHome(
        @Body request: CreateHomeRequestDto
    ): Response<ApiResponseDto<HomeResponseDto>>

    @GET("homes/lookup")
    suspend fun lookupHome(
        @Query("home_id") homeId: Long? = null,
        @Query("invite_code") inviteCode: String? = null
    ): Response<ApiResponseDto<HomeLookupResponseDto>>

    @POST("homes/join-requests/by-code")
    suspend fun createJoinRequestByCode(
        @Body request: CreateJoinRequestByCodeRequestDto
    ): Response<ApiResponseDto<HomeJoinRequestResponseDto>>

    @GET("homes/{homeId}")
    suspend fun getHome(
        @Path("homeId") homeId: Long
    ): Response<ApiResponseDto<HomeResponseDto>>

    @PATCH("homes/{homeId}")
    suspend fun updateHome(
        @Path("homeId") homeId: Long,
        @Body request: UpdateHomeRequestDto
    ): Response<ApiResponseDto<HomeResponseDto>>

    @POST("homes/{homeId}/regenerate-invite-code")
    suspend fun regenerateInviteCode(
        @Path("homeId") homeId: Long
    ): Response<ApiResponseDto<HomeResponseDto>>

    @POST("homes/{homeId}/join-requests")
    suspend fun createJoinRequestByHomeId(
        @Path("homeId") homeId: Long,
        @Body request: CreateJoinRequestDto
    ): Response<ApiResponseDto<HomeJoinRequestResponseDto>>

    @GET("homes/{homeId}/join-requests")
    suspend fun listHomeJoinRequests(
        @Path("homeId") homeId: Long,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20
    ): Response<ApiResponseDto<PageResponseDto<HomeJoinRequestResponseDto>>>

    @POST("homes/{homeId}/join-requests/{requestId}/approve")
    suspend fun approveJoinRequest(
        @Path("homeId") homeId: Long,
        @Path("requestId") requestId: Long,
        @Body request: ReviewJoinRequestDto
    ): Response<ApiResponseDto<HomeJoinRequestResponseDto>>

    @POST("homes/{homeId}/join-requests/{requestId}/reject")
    suspend fun rejectJoinRequest(
        @Path("homeId") homeId: Long,
        @Path("requestId") requestId: Long,
        @Body request: ReviewJoinRequestDto
    ): Response<ApiResponseDto<HomeJoinRequestResponseDto>>

    @GET("homes/{homeId}/members")
    suspend fun listHomeMembers(
        @Path("homeId") homeId: Long
    ): Response<ApiResponseDto<List<HomeMemberResponseDto>>>

    @POST("homes/{homeId}/members")
    suspend fun addHomeMember(
        @Path("homeId") homeId: Long,
        @Body request: AddHomeMemberRequestDto
    ): Response<ApiResponseDto<HomeMemberResponseDto>>

    @PATCH("homes/{homeId}/members/{userId}")
    suspend fun updateHomeMemberRole(
        @Path("homeId") homeId: Long,
        @Path("userId") userId: Long,
        @Body request: UpdateHomeMemberRoleRequestDto
    ): Response<ApiResponseDto<HomeMemberResponseDto>>

    @DELETE("homes/{homeId}/members/{userId}")
    suspend fun removeHomeMember(
        @Path("homeId") homeId: Long,
        @Path("userId") userId: Long
    ): Response<ApiResponseDto<JsonElement>>

    @POST("homes/{homeId}/leave")
    suspend fun leaveHome(
        @Path("homeId") homeId: Long
    ): Response<ApiResponseDto<JsonElement>>

    @GET("homes/{homeId}/rooms")
    suspend fun listRooms(
        @Path("homeId") homeId: Long,
        @Query("keyword") keyword: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 50
    ): Response<ApiResponseDto<PageResponseDto<RoomResponseDto>>>

    @POST("homes/{homeId}/rooms")
    suspend fun createRoom(
        @Path("homeId") homeId: Long,
        @Body request: CreateRoomRequestDto
    ): Response<ApiResponseDto<RoomResponseDto>>

    @PATCH("homes/{homeId}/rooms/{roomId}")
    suspend fun patchRoom(
        @Path("homeId") homeId: Long,
        @Path("roomId") roomId: Long,
        @Body request: PatchRoomRequestDto
    ): Response<ApiResponseDto<RoomResponseDto>>

    @DELETE("homes/{homeId}/rooms/{roomId}")
    suspend fun deleteRoom(
        @Path("homeId") homeId: Long,
        @Path("roomId") roomId: Long
    ): Response<ApiResponseDto<JsonElement>>
}
