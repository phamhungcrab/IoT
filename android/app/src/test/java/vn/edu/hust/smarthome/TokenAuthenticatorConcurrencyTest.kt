package vn.edu.hust.smarthome

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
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
import vn.edu.hust.smarthome.data.remote.auth.TokenAuthenticator
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.domain.model.DeviceQueryFilter
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UserProfile

class TokenAuthenticatorConcurrencyTest {

    private val seedUser = UserProfile(
        id = 10L,
        username = "qa_user",
        email = "qa@hust.edu.vn",
        fullName = "QA Engineer",
        systemRole = SystemRole.ROLE_USER,
        isActive = true,
        createdAt = null,
        homes = emptyList()
    )

    @Test
    fun `concurrent 401 responses trigger single-flight refresh preventing token family revocation`() = runBlocking {
        val server = MockWebServer()
        val refreshCallCount = AtomicInteger(0)
        val familyRevokedByReplay = AtomicBoolean(false)
        val rt1Consumed = AtomicBoolean(false)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/smarthome/api/v1/auth/refresh") -> {
                        refreshCallCount.incrementAndGet()
                        val body = request.body.readUtf8()
                        Thread.sleep(60) // Simulate network latency while 7 peer threads wait
                        if (body.contains("\"refresh_token\":\"RT_GEN_1\"")) {
                            if (rt1Consumed.compareAndSet(false, true)) {
                                MockResponse().setResponseCode(200).setBody(
                                    """
                                    {
                                      "code": 200,
                                      "success": true,
                                      "data": {
                                        "token_type": "Bearer",
                                        "access_token": "AT_GEN_2",
                                        "refresh_token": "RT_GEN_2",
                                        "expires_in_seconds": 900,
                                        "user": {
                                          "id": 10,
                                          "username": "qa_user",
                                          "email": "qa@hust.edu.vn",
                                          "full_name": "QA Engineer",
                                          "system_role": "ROLE_USER",
                                          "is_active": true,
                                          "homes": []
                                        }
                                      }
                                    }
                                    """.trimIndent()
                                )
                            } else {
                                // Backend AuthService.refresh() reuse detection revokes entire family!
                                familyRevokedByReplay.set(true)
                                MockResponse().setResponseCode(401).setBody(
                                    """{"code":401,"error":"Refresh token đã bị thu hồi","success":false}"""
                                )
                            }
                        } else {
                            MockResponse().setResponseCode(401).setBody(
                                """{"code":401,"error":"Invalid refresh token","success":false}"""
                            )
                        }
                    }
                    path.startsWith("/smarthome/api/v1/devices") -> {
                        val auth = request.getHeader("Authorization")
                        if (auth == "Bearer AT_GEN_2" && !familyRevokedByReplay.get()) {
                            MockResponse().setResponseCode(200).setBody(
                                """
                                {
                                  "code": 200,
                                  "success": true,
                                  "data": {
                                    "items": [],
                                    "page": 0,
                                    "size": 20,
                                    "total_elements": 0,
                                    "total_pages": 0,
                                    "has_next": false
                                  }
                                }
                                """.trimIndent()
                            )
                        } else {
                            MockResponse().setResponseCode(401).setBody(
                                """{"code":401,"error":"Chưa xác thực hoặc phiên đăng nhập không hợp lệ","success":false}"""
                            )
                        }
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        try {
            val tokenStore = InMemorySessionTokenStore()
            tokenStore.saveTokensAndUser(
                accessToken = "AT_EXPIRED_1",
                refreshToken = "RT_GEN_1",
                expiresInSeconds = 900L,
                user = seedUser
            )

            val baseUrl = server.url("/smarthome/api/v1/")
            val converter = SmartHomeJson.asConverterFactory("application/json".toMediaType())

            val refreshAuthApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(OkHttpClient())
                .addConverterFactory(converter)
                .build()
                .create(SmartHomeAuthApi::class.java)

            val authenticator = TokenAuthenticator(
                tokenStore = tokenStore,
                refreshAuthApiProvider = { refreshAuthApi }
            )

            val apiClient = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore))
                .authenticator(authenticator)
                .build()

            val deviceApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(apiClient)
                .addConverterFactory(converter)
                .build()
                .create(SmartHomeDeviceApi::class.java)

            val deviceRepo = DeviceRepositoryImpl(deviceApi = deviceApi)

            val results = (1..8).map {
                async(Dispatchers.IO) {
                    deviceRepo.getDevices(DeviceQueryFilter())
                }
            }.awaitAll()

            assertEquals("Must issue strictly 1 refresh call across 8 concurrent 401s", 1, refreshCallCount.get())
            assertTrue("All 8 concurrent requests must succeed after single-flight rotation", results.all { it is NetworkResult.Success })
            assertEquals("AT_GEN_2", tokenStore.currentAccessToken())
            assertEquals("RT_GEN_2", tokenStore.currentRefreshToken())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `refresh 401 wipes token store and transitions session to Unauthenticated while login 401 skips refresh`() = runBlocking {
        val server = MockWebServer()
        val refreshAttempts = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.endsWith("/auth/login") -> MockResponse().setResponseCode(401).setBody(
                        """{"code":401,"error":"Tên đăng nhập hoặc mật khẩu không chính xác","success":false}"""
                    )
                    path.endsWith("/auth/refresh") -> {
                        refreshAttempts.incrementAndGet()
                        MockResponse().setResponseCode(401).setBody(
                            """{"code":401,"error":"Refresh token đã bị thu hồi","success":false}"""
                        )
                    }
                    else -> MockResponse().setResponseCode(401).setBody(
                        """{"code":401,"error":"Expired JWT","success":false}"""
                    )
                }
            }
        }
        server.start()

        try {
            val tokenStore = InMemorySessionTokenStore()
            val baseUrl = server.url("/smarthome/api/v1/")
            val converter = SmartHomeJson.asConverterFactory("application/json".toMediaType())

            val refreshAuthApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(OkHttpClient())
                .addConverterFactory(converter)
                .build()
                .create(SmartHomeAuthApi::class.java)

            lateinit var authRepo: AuthRepositoryImpl
            val authenticator = TokenAuthenticator(
                tokenStore = tokenStore,
                refreshAuthApiProvider = { refreshAuthApi },
                onSessionExpired = { reason -> authRepo.handleSessionExpired(reason) }
            )

            val apiClient = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore))
                .authenticator(authenticator)
                .build()

            val authApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(apiClient)
                .addConverterFactory(converter)
                .build()
                .create(SmartHomeAuthApi::class.java)

            authRepo = AuthRepositoryImpl(authApi = authApi, tokenStore = tokenStore)

            // 1. Login 401 must NOT invoke /auth/refresh
            val loginRes = authRepo.login("wrong_user", "wrong_pass")
            assertEquals(0, refreshAttempts.get())
            assertTrue((loginRes as NetworkResult.Error).error is AppError.InvalidCredentials)

            // 2. Protected /auth/me 401 + rejected /auth/refresh 401 must wipe store & expire session
            tokenStore.saveTokensAndUser("AT_OLD", "RT_REVOKED", 900L, seedUser)
            val meRes = authRepo.refreshProfile()
            assertEquals(1, refreshAttempts.get())
            assertTrue((meRes as NetworkResult.Error).error is AppError.Unauthorized)
            assertNull(tokenStore.readSession())
            val state = authRepo.sessionState.value as SessionState.Unauthenticated
            assertEquals("Refresh token đã bị thu hồi", state.expiryReason)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `logout returning 401 does not trigger TokenAuthenticator refresh and clears session samples`() = runBlocking {
        val server = MockWebServer()
        val refreshAttempts = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.endsWith("/auth/logout") -> MockResponse().setResponseCode(401).setBody(
                        """{"code":401,"error":"Access token expired during logout","success":false}"""
                    )
                    path.endsWith("/auth/refresh") -> {
                        refreshAttempts.incrementAndGet()
                        MockResponse().setResponseCode(200)
                    }
                    path.contains("/devices/node-a") -> MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "code": 200,
                          "success": true,
                          "data": {
                            "id": "node-a",
                            "home_id": 1,
                            "name": "Node A",
                            "tb_device_id": "tb-a",
                            "tb_device_name": "NodeA",
                            "device_type": "ENVIRONMENT",
                            "connection_status": "ONLINE",
                            "latest_telemetry": {"temperature_c": 26.8},
                            "last_telemetry_ts": "2026-12-14T01:15:00Z"
                          }
                        }
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        try {
            val origin = "http://127.0.0.1:${server.port}"
            val tokenStore = InMemorySessionTokenStore()
            tokenStore.saveTokensAndUser(
                accessToken = "AT_EXPIRED_AT_LOGOUT",
                refreshToken = "RT_SHOULD_NOT_ROTATE",
                expiresInSeconds = 900L,
                user = seedUser,
                originUrl = origin
            )

            val baseUrl = server.url("/smarthome/api/v1/")
            val converter = SmartHomeJson.asConverterFactory("application/json".toMediaType())

            val refreshAuthApi = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(OkHttpClient())
                .addConverterFactory(converter)
                .build()
                .create(SmartHomeAuthApi::class.java)

            val authenticator = TokenAuthenticator(
                tokenStore = tokenStore,
                refreshAuthApiProvider = { refreshAuthApi },
                activeOriginProvider = { origin }
            )

            val apiClient = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore, activeOriginProvider = { origin }))
                .authenticator(authenticator)
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(apiClient)
                .addConverterFactory(converter)
                .build()

            val deviceRepo = DeviceRepositoryImpl(
                deviceApi = retrofit.create(SmartHomeDeviceApi::class.java)
            )
            val authRepo = AuthRepositoryImpl(
                authApi = retrofit.create(SmartHomeAuthApi::class.java),
                tokenStore = tokenStore,
                activeOriginProvider = { origin },
                onClearSessionArtifacts = { deviceRepo.clearSessionSamples() }
            )

            deviceRepo.getDeviceDetail("node-a")
            assertEquals(1, deviceRepo.observeSessionSamples("node-a").value.size)

            val logoutResult = authRepo.logout(logoutAll = false)
            assertTrue(logoutResult is NetworkResult.Success)
            assertEquals("POST /auth/logout 401 must never trigger /auth/refresh", 0, refreshAttempts.get())
            assertNull(tokenStore.readSession())
            assertTrue(deviceRepo.observeSessionSamples("node-a").value.isEmpty())
            assertEquals(SessionState.Unauthenticated(null), authRepo.sessionState.value)
        } finally {
            server.shutdown()
        }
    }
}
