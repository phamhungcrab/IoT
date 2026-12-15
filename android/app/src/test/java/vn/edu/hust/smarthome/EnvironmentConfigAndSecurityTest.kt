package vn.edu.hust.smarthome

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.data.local.InMemoryEnvironmentStore
import vn.edu.hust.smarthome.data.local.InMemorySessionTokenStore
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.interceptor.AuthHeaderInterceptor
import vn.edu.hust.smarthome.data.remote.interceptor.DynamicBaseUrlInterceptor
import vn.edu.hust.smarthome.data.remote.interceptor.RedactingLoggingInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.data.repository.EnvironmentRepositoryImpl
import vn.edu.hust.smarthome.domain.model.SessionState
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.domain.model.UserProfile

class EnvironmentConfigAndSecurityTest {

    @Test
    fun `PRODUCTION https api_taika_id_vn is default out of the box and enforces HTTPS while preserving local fallback`() = runTest {
        val repo = EnvironmentRepositoryImpl(
            store = InMemoryEnvironmentStore()
        )

        assertEquals(AppEnvironment.PRODUCTION, repo.endpointSettings.value.environment)
        assertTrue(repo.endpointSettings.value.isHttps)
        assertEquals(
            "https://api.taika.id.vn/smarthome/api/v1/",
            repo.endpointSettings.value.apiBaseUrl
        )
        assertEquals(
            "https://api.taika.id.vn/actuator/health",
            repo.endpointSettings.value.healthUrl
        )

        val rejectedHttp = repo.updateEnvironment(
            environment = AppEnvironment.PRODUCTION,
            customOriginOverride = "http://100.72.238.14:8090"
        )
        assertTrue("PRODUCTION must reject non-HTTPS origin override", rejectedHttp.isFailure)
        assertEquals(AppEnvironment.PRODUCTION, repo.endpointSettings.value.environment)

        // Internal fallback (DEVELOPMENT) remains selectable for whitelisted local/Tailscale IP
        assertTrue(repo.updateEnvironment(AppEnvironment.DEVELOPMENT, null).isSuccess)
        assertEquals(
            "http://100.72.238.14:8090/smarthome/api/v1/",
            repo.endpointSettings.value.apiBaseUrl
        )

        val rejectedUnwhitelistedCleartext = repo.updateEnvironment(
            environment = AppEnvironment.DEVELOPMENT,
            customOriginOverride = "http://untrusted-cleartext.example.com:8090"
        )
        assertTrue(
            "Cleartext HTTP must be rejected for non-whitelisted external hosts",
            rejectedUnwhitelistedCleartext.isFailure
        )

        val acceptedHttps = repo.updateEnvironment(
            environment = AppEnvironment.PRODUCTION,
            customOriginOverride = "https://smarthome.hust.edu.vn/"
        )
        assertTrue(acceptedHttps.isSuccess)
        assertTrue(repo.endpointSettings.value.isHttps)
        assertEquals(
            "https://smarthome.hust.edu.vn/smarthome/api/v1/",
            repo.endpointSettings.value.apiBaseUrl
        )

        repo.resetToDefault()
        assertEquals(AppEnvironment.PRODUCTION, repo.endpointSettings.value.environment)
        assertEquals(
            "https://api.taika.id.vn/smarthome/api/v1/",
            repo.endpointSettings.value.apiBaseUrl
        )
    }

    @Test
    fun `DynamicBaseUrlInterceptor switches target host at runtime and checkServerHealth parses UP`() = runTest {
        val serverA = MockWebServer()
        val serverB = MockWebServer()
        serverA.start()
        serverB.start()
        try {
            serverA.enqueue(MockResponse().setResponseCode(200).setBody("""{"groups":["liveness"],"status":"UP"}"""))
            serverB.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

            val repo = EnvironmentRepositoryImpl(
                store = InMemoryEnvironmentStore(),
                defaultEnvironment = AppEnvironment.DEVELOPMENT
            )
            val originA = "http://127.0.0.1:${serverA.port}"
            val originB = "http://127.0.0.1:${serverB.port}"

            assertTrue(repo.updateEnvironment(AppEnvironment.DEVELOPMENT, originA).isSuccess)
            val health = repo.checkServerHealth()
            assertTrue(health.isReachable)
            assertEquals("UP", health.statusText)
            assertEquals("/actuator/health", serverA.takeRequest().path)

            val client = OkHttpClient.Builder()
                .addInterceptor(DynamicBaseUrlInterceptor { repo.endpointSettings.value })
                .build()

            assertTrue(repo.updateEnvironment(AppEnvironment.TESTING, originB).isSuccess)
            val req = Request.Builder()
                .url("http://100.72.238.14:8090/smarthome/api/v1/devices?page=0")
                .build()
            client.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals("/smarthome/api/v1/devices?page=0", serverB.takeRequest().path)
        } finally {
            serverA.shutdown()
            serverB.shutdown()
        }
    }

    @Test
    fun `RedactingLoggingInterceptor scrubs Authorization headers and JSON passwords and tokens`() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Set-Cookie", "sid=top_secret_cookie_val")
                    .setBody("""{"access_token":"secret_jwt_abc","refresh_token":"secret_rt_xyz"}""")
            )

            val capturedLogs = mutableListOf<String>()
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    RedactingLoggingInterceptor(
                        isEnabled = true,
                        logger = { capturedLogs.add(it) }
                    )
                )
                .build()

            val body = """{"username_or_email":"student","password":"MySuperSecretPassword123!"}"""
                .toRequestBody("application/json".toMediaType())

            val req = Request.Builder()
                .url(server.url("/smarthome/api/v1/auth/login"))
                .header("Authorization", "Bearer raw_jwt_should_never_leak")
                .post(body)
                .build()

            client.newCall(req).execute().close()

            val joined = capturedLogs.joinToString("\n")
            assertFalse(joined.contains("raw_jwt_should_never_leak"))
            assertFalse(joined.contains("MySuperSecretPassword123!"))
            assertFalse(joined.contains("secret_jwt_abc"))
            assertFalse(joined.contains("secret_rt_xyz"))
            assertFalse(joined.contains("top_secret_cookie_val"))
            assertTrue(joined.contains("<REDACTED>"))

            // Fallback scrub when >16 KiB peekBody truncates JSON before the closing quote
            val syntheticRawToken = listOf("ey" + "JheaderSeg", "ey" + "JpayloadSeg", "sigSeg99").joinToString(".")
            val truncatedChunk = """{"access_token":"$syntheticRawToken"""
            val scrubbedTruncated = RedactingLoggingInterceptor.redactSensitiveJsonFields(truncatedChunk)
            assertFalse(scrubbedTruncated.contains("JpayloadSeg"))
            assertTrue(scrubbedTruncated.contains("<REDACTED>"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `cross-origin environment switch clears session samples and blocks cross-host Bearer leakage`() = runTest {
        val serverA = MockWebServer()
        val serverB = MockWebServer()
        serverA.start()
        serverB.start()
        try {
            val originA = "http://127.0.0.1:${serverA.port}"
            val originB = "http://127.0.0.1:${serverB.port}"

            serverA.enqueue(
                MockResponse().setResponseCode(200).setBody(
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
                        "latest_telemetry": {"temperature_c": 27.5},
                        "last_telemetry_ts": "2026-12-14T01:10:00Z"
                      }
                    }
                    """.trimIndent()
                )
            )
            serverB.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":401,"success":false}"""))

            val tokenStore = InMemorySessionTokenStore()
            lateinit var authRepo: AuthRepositoryImpl
            lateinit var deviceRepo: DeviceRepositoryImpl

            val envRepo = EnvironmentRepositoryImpl(
                store = InMemoryEnvironmentStore(),
                defaultEnvironment = AppEnvironment.DEVELOPMENT,
                onOriginChanged = { _, _ ->
                    deviceRepo.clearSessionSamples()
                    authRepo.handleOriginChanged()
                }
            )

            val converter = SmartHomeJson.asConverterFactory("application/json".toMediaType())
            val client = OkHttpClient.Builder()
                .addInterceptor(DynamicBaseUrlInterceptor { envRepo.endpointSettings.value })
                .addInterceptor(
                    AuthHeaderInterceptor(
                        tokenStore = tokenStore,
                        activeOriginProvider = { envRepo.endpointSettings.value.activeOriginUrl }
                    )
                )
                .build()

            val retrofit = Retrofit.Builder()
                .baseUrl("http://100.72.238.14:8090/smarthome/api/v1/")
                .client(client)
                .addConverterFactory(converter)
                .build()

            deviceRepo = DeviceRepositoryImpl(
                deviceApi = retrofit.create(SmartHomeDeviceApi::class.java)
            )
            authRepo = AuthRepositoryImpl(
                authApi = retrofit.create(SmartHomeAuthApi::class.java),
                tokenStore = tokenStore,
                activeOriginProvider = { envRepo.endpointSettings.value.activeOriginUrl },
                onClearSessionArtifacts = { deviceRepo.clearSessionSamples() }
            )

            assertTrue(envRepo.updateEnvironment(AppEnvironment.DEVELOPMENT, originA).isSuccess)

            val seedUser = UserProfile(
                id = 1L,
                username = "student_a",
                email = "a@hust.edu.vn",
                fullName = "Student A",
                systemRole = SystemRole.ROLE_USER,
                isActive = true,
                createdAt = null,
                homes = emptyList()
            )
            tokenStore.saveTokensAndUser(
                accessToken = "AT_BOUND_TO_ORIGIN_A",
                refreshToken = "RT_BOUND_TO_ORIGIN_A",
                expiresInSeconds = 900L,
                user = seedUser,
                originUrl = originA
            )
            authRepo.handleTokensRotated(seedUser)

            // 1. Same-origin request to Server A receives Authorization header and records telemetry sample
            deviceRepo.getDeviceDetail("node-a")
            assertEquals("Bearer AT_BOUND_TO_ORIGIN_A", serverA.takeRequest().getHeader("Authorization"))
            assertEquals(1, deviceRepo.observeSessionSamples("node-a").value.size)

            // 2. Direct cross-host call to Server B with Server A's bound token MUST NOT leak Authorization header
            val directCrossHostClient = OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStore = tokenStore))
                .build()
            directCrossHostClient.newCall(
                Request.Builder().url("$originB/smarthome/api/v1/devices").build()
            ).execute().close()
            assertNull(
                "AuthHeaderInterceptor must never leak Origin A's Bearer token to Origin B",
                serverB.takeRequest().getHeader("Authorization")
            )

            // 3. Switching active environment from Origin A -> Origin B clears tokenStore, samples, and resets session
            assertTrue(envRepo.updateEnvironment(AppEnvironment.TESTING, originB).isSuccess)
            assertNull(tokenStore.readSession())
            assertTrue(deviceRepo.observeSessionSamples("node-a").value.isEmpty())
            val resetState = authRepo.sessionState.value as SessionState.Unauthenticated
            assertEquals(AuthRepositoryImpl.ORIGIN_SWITCHED_MESSAGE, resetState.expiryReason)
        } finally {
            serverA.shutdown()
            serverB.shutdown()
        }
    }
}
