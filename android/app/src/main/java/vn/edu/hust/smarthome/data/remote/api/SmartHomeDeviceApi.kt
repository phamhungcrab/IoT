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
import vn.edu.hust.smarthome.data.remote.dto.DeviceAttributesResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceLatestTelemetryResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceRpcSupportResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RpcCommandRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RpcCommandResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PageResponseDto
import vn.edu.hust.smarthome.data.remote.dto.PatchDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ProvisionChallengeRequestDto
import vn.edu.hust.smarthome.data.remote.dto.ProvisionChallengeResponseDto
import vn.edu.hust.smarthome.data.remote.dto.ProvisionedDeviceCredentialsResponseDto
import vn.edu.hust.smarthome.data.remote.dto.RegisterX509DeviceRequestDto
import vn.edu.hust.smarthome.data.remote.dto.RotateDeviceTokenResponseDto
import vn.edu.hust.smarthome.data.remote.dto.TelemetryHistoryResponseDto
import vn.edu.hust.smarthome.data.remote.dto.UpdateDeviceRequestDto

/**
 * Matches Backend v2 /v3/api-docs DeviceController & DeviceProvisioningController 1:1:
 * - Request/Response JSON bodies use snake_case.
 * - Query & Path parameters use camelCase + flat Spring Data Pageable params (page, size, sort).
 */
interface SmartHomeDeviceApi {
    @GET("devices")
    suspend fun listDevices(
        @Query("home_id") homeId: Long? = null,
        @Query("room_id") roomId: Long? = null,
        @Query("device_type") deviceType: String? = null,
        @Query("connection_status") connectionStatus: String? = null,
        @Query("keyword") keyword: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
        @Query("sort") sort: String? = "createdAt,desc"
    ): Response<ApiResponseDto<PageResponseDto<DeviceResponseDto>>>

    @GET("devices/{deviceId}")
    suspend fun getDevice(
        @Path("deviceId") deviceId: String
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

    @POST("devices/{deviceId}/rotate-token")
    suspend fun rotateDeviceToken(
        @Path("deviceId") deviceId: String
    ): Response<ApiResponseDto<RotateDeviceTokenResponseDto>>

    @GET("devices/{deviceId}/telemetry/history")
    suspend fun getTelemetryHistory(
        @Path("deviceId") deviceId: String,
        @Query("keys") keys: String? = null,
        @Query("start_ts") startTs: String,
        @Query("end_ts") endTs: String,
        @Query("interval_ms") intervalMs: Long? = null,
        @Query("agg") agg: String = "NONE",
        @Query("limit") limit: Int? = null
    ): Response<ApiResponseDto<TelemetryHistoryResponseDto>>

    @GET("devices/{deviceId}/telemetry/latest")
    suspend fun getLatestTelemetry(
        @Path("deviceId") deviceId: String,
        @Query("keys") keys: String? = null,
        @Query("refresh") refresh: Boolean = false
    ): Response<ApiResponseDto<DeviceLatestTelemetryResponseDto>>

    @GET("devices/{deviceId}/attributes")
    suspend fun getDeviceAttributes(
        @Path("deviceId") deviceId: String,
        @Query("scope") scope: String = "CLIENT_SCOPE",
        @Query("keys") keys: String? = null
    ): Response<ApiResponseDto<DeviceAttributesResponseDto>>

    @DELETE("devices/{deviceId}")
    suspend fun deleteDevice(
        @Path("deviceId") deviceId: String
    ): Response<ApiResponseDto<JsonElement>>

    /** RPC manifest + minimal SDUI resolved from the device's ThingsBoard OTA package. */
    @GET("devices/rpc/support")
    suspend fun getRpcSupport(
        @Query("device_id") deviceId: String
    ): Response<ApiResponseDto<DeviceRpcSupportResponseDto>>

    /** Two-way ThingsBoard RPC validated server-side against `rpc_methods[].params_schema`. */
    @POST("devices/rpc/command")
    suspend fun sendRpcCommand(
        @Body request: RpcCommandRequestDto
    ): Response<ApiResponseDto<RpcCommandResponseDto>>

    @POST("homes/{homeId}/devices/provision-challenge")
    suspend fun requestProvisionChallenge(
        @Path("homeId") homeId: Long,
        @Body request: ProvisionChallengeRequestDto
    ): Response<ApiResponseDto<ProvisionChallengeResponseDto>>

    @POST("homes/{homeId}/devices/register-x509")
    suspend fun registerDeviceX509(
        @Path("homeId") homeId: Long,
        @Body request: RegisterX509DeviceRequestDto
    ): Response<ApiResponseDto<ProvisionedDeviceCredentialsResponseDto>>
}
