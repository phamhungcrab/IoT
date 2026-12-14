package vn.edu.hust.smarthome

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.InMemorySessionTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceAttributes
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.HomeMembership
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.RealtimeEventCategory
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UserProfile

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

    @Test
    fun `Homeowner control commands, realtime demo ticks, raw server toggle, and logout cleanup work end-to-end`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val deviceApi = Retrofit.Builder()
                .baseUrl(server.url("/smarthome/api/v1/"))
                .client(OkHttpClient())
                .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(SmartHomeDeviceApi::class.java)

            val repo = DeviceRepositoryImpl(deviceApi = deviceApi)
            assertTrue("Demo simulation should be enabled by default for Homeowner showcase", repo.demoSimulationEnabled.value)

            val homeowner = UserProfile(
                id = 1L,
                username = "chu_nha",
                email = "owner@hust.edu.vn",
                fullName = "Chủ Nhà",
                systemRole = SystemRole.ROLE_USER,
                isActive = true,
                createdAt = null,
                homes = listOf(HomeMembership(homeId = 1L, homeName = "Nhà HUST", homeRole = HomeRole.OWNER))
            )
            val member = homeowner.copy(
                id = 2L,
                homes = listOf(HomeMembership(homeId = 1L, homeName = "Nhà HUST", homeRole = HomeRole.MEMBER))
            )
            assertTrue(homeowner.canControlDevice(1L))
            assertFalse(member.canControlDevice(1L))

            val emptyAttrs = DeviceAttributes(
                nodeId = null, role = null, env = null, tempSensor = null,
                lightSensor = null, firmwareVersion = null, tbDeviceName = null,
                tlsEnabled = null, rawAttributes = emptyMap()
            )
            val rawOfflineEnv = SmartDevice(
                id = "env-living",
                homeId = 1L,
                roomId = 10L,
                roomName = "Phòng Khách",
                name = "Cảm biến Phòng Khách",
                tbDeviceId = "tb-env-1",
                tbDeviceName = "Env1",
                deviceType = DeviceType.ENVIRONMENT,
                connectionStatus = ConnectionStatus.OFFLINE,
                attributes = emptyAttrs,
                environmentTelemetry = EnvironmentTelemetry(
                    temperatureC = null, humidityPct = null, lightLux = null, lightRaw = null,
                    lampOn = null, fanOn = null, mode = null,
                    sensorHealth = SensorHealth.UNKNOWN, uptimeMs = null
                ),
                securityTelemetry = null,
                rawTelemetry = emptyMap(),
                lastTelemetryTs = null,
                lastSeenAt = null,
                createdAt = null,
                updatedAt = null,
                isTelemetryStale = true
            )
            val rawOfflineSec = SmartDevice(
                id = "sec-door",
                homeId = 1L,
                roomId = 11L,
                roomName = "Cửa Ra Vào",
                name = "An ninh Cửa Chính",
                tbDeviceId = "tb-sec-1",
                tbDeviceName = "Sec1",
                deviceType = DeviceType.SECURITY,
                connectionStatus = ConnectionStatus.OFFLINE,
                attributes = emptyAttrs,
                environmentTelemetry = null,
                securityTelemetry = SecurityTelemetry(
                    securityMode = null, motionDetected = null, alarmOn = null,
                    servoAngle = null, eventType = null, triggerSource = null, uptimeMs = null
                ),
                rawTelemetry = emptyMap(),
                lastTelemetryTs = null,
                lastSeenAt = null,
                createdAt = null,
                updatedAt = null,
                isTelemetryStale = true
            )

            // 1. Demo mode populates realistic live readings & seeds chart history immediately
            val liveEnv0 = repo.effectiveDevice(rawOfflineEnv)
            assertEquals(ConnectionStatus.ONLINE, liveEnv0.connectionStatus)
            assertNotNull(liveEnv0.environmentTelemetry?.temperatureC)
            assertEquals("AUTO", liveEnv0.environmentTelemetry?.mode)
            val initialSamples = repo.observeSessionSamples("env-living").value
            assertTrue("Initial demo chart should be pre-seeded (>= 6 points)", initialSamples.size >= 6)
            val luxBeforeLamp = liveEnv0.environmentTelemetry!!.lightLux!!

            // 2. Manual SetLamp(true) switches mode from AUTO -> MANUAL and boosts light lux
            val lampRes = repo.executeControlCommand(liveEnv0, DeviceControlCommand.SetLamp(enabled = true))
            assertTrue(lampRes is NetworkResult.Success)
            val liveEnvAfterLamp = repo.effectiveDevice(rawOfflineEnv)
            assertEquals(true, liveEnvAfterLamp.environmentTelemetry?.lampOn)
            assertEquals("MANUAL", liveEnvAfterLamp.environmentTelemetry?.mode)
            assertTrue(liveEnvAfterLamp.environmentTelemetry!!.lightLux!! > luxBeforeLamp)

            // 3. Security controls update door angle and security mode + emit realtime feed events
            repo.executeControlCommand(rawOfflineSec, DeviceControlCommand.SetSecurityMode("AWAY"))
            repo.executeControlCommand(rawOfflineSec, DeviceControlCommand.SetDoorAngle(45))
            val liveSec = repo.effectiveDevice(rawOfflineSec)
            assertEquals("AWAY", liveSec.securityTelemetry?.securityMode)
            assertEquals(45, liveSec.securityTelemetry?.servoAngle)
            assertTrue(repo.realtimeFeedEvents.value.any { it.category == RealtimeEventCategory.SECURITY })
            assertTrue(repo.realtimeFeedEvents.value.any { it.category == RealtimeEventCategory.CONTROL })

            // 4. Realtime tick evolves telemetry samples and feed
            val samplesBeforeTick = repo.observeSessionSamples("env-living").value.size
            repo.emitDemoTelemetryTick(listOf(liveEnvAfterLamp, liveSec))
            assertEquals(samplesBeforeTick + 1, repo.observeSessionSamples("env-living").value.size)

            // 5. Turning OFF demo simulation immediately restores authentic raw server state (null sensors, OFFLINE)
            repo.setDemoSimulationEnabled(false)
            val restoredRawEnv = repo.effectiveDevice(liveEnvAfterLamp)
            assertEquals(ConnectionStatus.OFFLINE, restoredRawEnv.connectionStatus)
            assertNull(restoredRawEnv.environmentTelemetry?.temperatureC)
            assertTrue(repo.observeSessionSamples("env-living").value.isEmpty())

            // 6. Re-enabling demo and calling clearSessionSamples() resets overlays & feed events on logout
            repo.setDemoSimulationEnabled(true)
            repo.executeControlCommand(rawOfflineSec, DeviceControlCommand.SetAlarm(true))
            assertTrue(repo.realtimeFeedEvents.value.isNotEmpty())
            repo.clearSessionSamples()
            assertTrue(repo.realtimeFeedEvents.value.isEmpty())
            assertTrue(repo.observeSessionSamples("env-living").value.isEmpty())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `executeControlCommand rejects actuation when demo simulation is disabled and clearSessionSamples restores showcase default`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val deviceApi = Retrofit.Builder()
                .baseUrl(server.url("/smarthome/api/v1/"))
                .client(OkHttpClient())
                .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(SmartHomeDeviceApi::class.java)

            val repo = DeviceRepositoryImpl(deviceApi = deviceApi)
            val emptyAttrs = DeviceAttributes(
                nodeId = null, role = null, env = null, tempSensor = null,
                lightSensor = null, firmwareVersion = null, tbDeviceName = null,
                tlsEnabled = null, rawAttributes = emptyMap()
            )
            val rawDevice = SmartDevice(
                id = "env-test",
                homeId = 1L,
                roomId = 10L,
                roomName = "Phòng Khách",
                name = "Thiết bị Khách",
                tbDeviceId = "tb-1",
                tbDeviceName = "Env1",
                deviceType = DeviceType.ENVIRONMENT,
                connectionStatus = ConnectionStatus.OFFLINE,
                attributes = emptyAttrs,
                environmentTelemetry = null,
                securityTelemetry = null,
                rawTelemetry = emptyMap(),
                lastTelemetryTs = null,
                lastSeenAt = null,
                createdAt = null,
                updatedAt = null,
                isTelemetryStale = true
            )

            repo.setDemoSimulationEnabled(false)
            assertFalse(repo.demoSimulationEnabled.value)

            val blockedResult = repo.executeControlCommand(rawDevice, DeviceControlCommand.SetLamp(true))
            assertTrue(blockedResult is NetworkResult.Error)
            val err = (blockedResult as NetworkResult.Error).error
            assertTrue(err is AppError.ValidationError)
            assertTrue(err.userMessage.contains("Mô phỏng trình diễn"))
            assertTrue("Feed must remain untouched when demo simulation is OFF", repo.realtimeFeedEvents.value.isEmpty())
            assertEquals("AUTO", repo.homeAutomationState.value.envMode)

            repo.clearSessionSamples()
            assertTrue("clearSessionSamples must restore showcase default for next login", repo.demoSimulationEnabled.value)
        } finally {
            server.shutdown()
        }
    }
}
