package vn.edu.hust.smarthome.data.remote.api

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.CreateDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PageResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PatchDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateDeviceRequestDto

/**
 * Matches /v3/api-docs DeviceController 1:1:
 * - Request/Response JSON bodies use snake_case.
 * - Query & Path parameters use camelCase + flat Spring Data Pageable params (page, size, sort).
 */
interface SmartHomeDeviceApi {
    @GET("devices")
    suspend fun listDevices(
        @Query("homeId") homeId: Long? = null,
        @Query("roomId") roomId: Long? = null,
        @Query("deviceType") deviceType: String? = null,
        @Query("connectionStatus") connectionStatus: String? = null,
        @Query("keyword") keyword: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
        @Query("sort") sort: String? = "createdAt,desc"
    ): Response<ApiResponseDto<PageResponseDto<DeviceResponseDto>>>

    @GET("devices/{deviceId}")
    suspend fun getDevice(
        @Path("deviceId") deviceId: String
    ): Response<ApiResponseDto<DeviceResponseDto>>

    @POST("devices")
    suspend fun createDevice(
        @Body request: CreateDeviceRequestDto
    ): Response<ApiResponseDto<DeviceResponseDto>>

    @PUT("devices/{deviceId}")
    suspend fun updateDevice(
        @Path("deviceId") deviceId: String,
        @Body request: UpdateDeviceRequestDto
    ): Response<ApiResponseDto<DeviceResponseDto>>

    @PATCH("devices/{deviceId}")
    suspend fun patchDevice(
        @Path("deviceId") deviceId: String,
        @Body request: PatchDeviceRequestDto
    ): Response<ApiResponseDto<DeviceResponseDto>>

    @DELETE("devices/{deviceId}")
    suspend fun deleteDevice(
        @Path("deviceId") deviceId: String
    ): Response<ApiResponseDto<JsonElement>>
}
