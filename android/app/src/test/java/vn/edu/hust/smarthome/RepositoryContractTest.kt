package vn.edu.hust.smarthome

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.InMemorySessionTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.SessionState

class RepositoryContractTest {

    @Test
    fun `DeviceRepository sends camelCase query parameters and accumulates session telemetry samples`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "items": [
                          {
                            "id": "node-a",
                            "home_id": 10,
                            "room_id": 3,
                            "room_name": "Phòng Khách",
                            "name": "Node A",
                            "tb_device_id": "tb-a",
                            "tb_device_name": "NodeA",
                            "device_type": "ENVIRONMENT",
                            "connection_status": "ONLINE",
                            "latest_telemetry": {"temperature_c": 29.0, "humidity_pct": 64.0, "light_lux": 135.0},
                            "last_telemetry_ts": "2026-12-14T00:40:00Z"
                          }
                        ],
                        "page": 1,
                        "size": 15,
                        "total_elements": 16,
                        "total_pages": 2,
                        "has_next": false
                      }
                    }
                    """.trimIndent()
                )
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "code": 200,
                      "success": true,
                      "data": {
                        "id": "node-a",
                        "home_id": 10,
                        "room_id": 3,
                        "room_name": "Phòng Khách",
                        "name": "Node A",
                        "tb_device_id": "tb-a",
                        "tb_device_name": "NodeA",
                        "device_type": "ENVIRONMENT",
                        "connection_status": "ONLINE",
                        "latest_telemetry": {"temperature_c": 29.4, "humidity_pct": 63.5, "light_lux": 140.0},
                        "last_telemetry_ts": "2026-12-14T00:40:05Z"
                      }
                    }
                    """.trimIndent()
                )
            )

            val tokenStore = InMemorySessionTokenStore()
            val client = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore))
                .build()
            val deviceApi = Retrofit.Builder()
                .baseUrl(server.url("/smarthome/api/v1/"))
                .client(client)
                .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(SmartHomeDeviceApi::class.java)

            val repo = DeviceRepositoryImpl(deviceApi = deviceApi)
            val listResult = repo.getDevices(
                DeviceQueryFilter(
                    homeId = 10L,
                    roomId = 3L,
                    deviceType = DeviceType.ENVIRONMENT,
                    connectionStatus = ConnectionStatus.ONLINE,
                    keyword = "Node",
                    page = 1,
                    size = 15,
                    sort = "createdAt,desc"
                )
            )
            assertTrue(listResult is NetworkResult.Success)

            val recordedUrl = server.takeRequest().requestUrl!!
            assertEquals("10", recordedUrl.queryParameter("homeId"))
            assertEquals("3", recordedUrl.queryParameter("roomId"))
            assertEquals("ENVIRONMENT", recordedUrl.queryParameter("deviceType"))
            assertEquals("ONLINE", recordedUrl.queryParameter("connectionStatus"))
            assertEquals("Node", recordedUrl.queryParameter("keyword"))
            assertEquals("1", recordedUrl.queryParameter("page"))
            assertEquals("15", recordedUrl.queryParameter("size"))
            assertEquals("createdAt,desc", recordedUrl.queryParameter("sort"))

            val detailResult = repo.getDeviceDetail("node-a")
            assertTrue(detailResult is NetworkResult.Success)
            val samples = repo.observeSessionSamples("node-a").value
            assertEquals(2, samples.size)
            assertEquals(29.0, samples[0].temperatureC!!, 0.001)
            assertEquals(29.4, samples[1].temperatureC!!, 0.001)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `AuthRepository changePassword clears revoked session tokens and transitions to Unauthenticated`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "code": 201,
                      "success": true,
                      "data": {
                        "token_type": "Bearer",
                        "access_token": "AT_INIT",
                        "refresh_token": "RT_INIT",
                        "expires_in_seconds": 900,
                        "user": {
                          "id": 99,
                          "username": "new_user",
                          "email": "new@hust.edu.vn",
                          "full_name": "New User",
                          "system_role": "ROLE_USER",
                          "is_active": true,
                          "homes": []
                        }
                      }
                    }
                    """.trimIndent()
                )
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"code":200,"data":null,"message":"Đổi mật khẩu thành công","success":true}"""
                )
            )

            val tokenStore = InMemorySessionTokenStore()
            val client = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore))
                .build()
            val authApi = Retrofit.Builder()
                .baseUrl(server.url("/smarthome/api/v1/"))
                .client(client)
                .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(SmartHomeAuthApi::class.java)

            val repo = AuthRepositoryImpl(authApi = authApi, tokenStore = tokenStore)
            val reg = repo.register("new_user", "new@hust.edu.vn", "ValidPass123", "New User")
            assertTrue(reg is NetworkResult.Success)
            val authState = repo.sessionState.value as SessionState.Authenticated
            assertNull(authState.selectedHomeId)

            val pwChange = repo.changePassword("ValidPass123", "UpdatedPass456")
            assertTrue(pwChange is NetworkResult.Success)
            assertNull("Stored tokens must be cleared after password change revokes refresh tokens", tokenStore.readSession())
            assertTrue(repo.sessionState.value is SessionState.Unauthenticated)
        } finally {
            server.shutdown()
        }
    }
}
