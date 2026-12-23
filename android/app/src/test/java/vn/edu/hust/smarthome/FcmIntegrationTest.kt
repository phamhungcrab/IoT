package vn.edu.hust.smarthome

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.alert.AlertEvaluationOutcome
import vn.edu.hust.smarthome.core.alert.FcmAlertPayloadParser
import vn.edu.hust.smarthome.core.alert.IntrusionAlertDetector
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.local.FcmTokenLocalStore
import vn.edu.hust.smarthome.data.local.SessionTokenStore
import vn.edu.hust.smarthome.data.local.StoredSessionSnapshot
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeAuthApi
import vn.edu.hust.smarthome.data.remote.api.SmartHomeFcmApi
import vn.edu.hust.smarthome.data.remote.interceptor.RedactingLoggingInterceptor
import vn.edu.hust.smarthome.data.repository.AuthRepositoryImpl
import vn.edu.hust.smarthome.data.repository.FcmRepositoryImpl
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.UserProfile
import vn.edu.hust.smarthome.domain.repository.FcmPushSyncState

@OptIn(ExperimentalCoroutinesApi::class)
class FcmIntegrationTest {

    private class InMemoryFcmStore : FcmTokenLocalStore {
        private var deviceId = "android-test-device-001"
        private var token: String? = null
        private var syncedSig: String? = null

        override fun getOrCreateDeviceIdentifier(): String = deviceId
        override fun currentToken(): String? = token
        override fun saveToken(token: String) { this.token = token }
        override fun lastSyncedSignature(): String? = syncedSig
        override fun markSynced(signature: String) { this.syncedSig = signature }
        override fun clearSyncedState() { this.syncedSig = null }
    }

    @Test
    fun `registers, deduplicates, unregisters FCM token and includes fcm_token in logout`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/smarthome/api/v1/"))
                .client(OkHttpClient())
                .addConverterFactory(SmartHomeJson.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
                .build()
            val fcmApi = retrofit.create(SmartHomeFcmApi::class.java)
            val authApi = retrofit.create(SmartHomeAuthApi::class.java)

            val store = InMemoryFcmStore()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val fcmRepo = FcmRepositoryImpl(
                fcmApi = fcmApi,
                localStore = store,
                onUnauthorizedSession = {},
                tokenFetcher = { "fcm_sample_token_123456" },
                deviceNameProvider = { "OPPO CPH2109" },
                ioDispatcher = dispatcher
            )

            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"success":true,"code":200,"data":{"id":7,"platform":"ANDROID","device_identifier":"android-test-device-001","device_name":"OPPO CPH2109","token_preview":"fcm_...3456","is_active":true}}"""
                )
            )
            val reg1 = fcmRepo.registerCurrentToken(userId = 1L, activeOriginUrl = "https://api.taika.id.vn")
            assertTrue(reg1 is NetworkResult.Success)
            assertEquals(FcmPushSyncState.REGISTERED, fcmRepo.syncState.value)

            val req1 = server.takeRequest()
            assertEquals("POST", req1.method)
            assertEquals("/smarthome/api/v1/users/me/fcm-tokens", req1.path)
            val body1 = req1.body.readUtf8()
            assertTrue(body1.contains("\"token\":\"fcm_sample_token_123456\""))
            assertTrue(body1.contains("\"platform\":\"ANDROID\""))
            assertTrue(body1.contains("\"device_identifier\":\"android-test-device-001\""))
            assertTrue(body1.contains("\"device_name\":\"OPPO CPH2109\""))

            // Repeated call with same user + origin + token is skipped (no extra HTTP call)
            val reg2 = fcmRepo.registerCurrentToken(userId = 1L, activeOriginUrl = "https://api.taika.id.vn")
            assertTrue(reg2 is NetworkResult.Success)
            assertEquals(1, server.requestCount)

            // Unregister calls POST /users/me/fcm-tokens/unregister
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"success":true,"code":200,"data":null}"""))
            val unreg = fcmRepo.unregisterCurrentToken()
            assertTrue(unreg is NetworkResult.Success)
            assertEquals(FcmPushSyncState.UNREGISTERED, fcmRepo.syncState.value)
            val req2 = server.takeRequest()
            assertEquals("/smarthome/api/v1/users/me/fcm-tokens/unregister", req2.path)
            assertTrue(req2.body.readUtf8().contains("\"token\":\"fcm_sample_token_123456\""))

            // Auth logout includes fcm_token when provided
            val tokenStore = object : SessionTokenStore {
                private var acc: String? = "acc-1"
                private var ref: String? = "ref-1"
                override fun readSession(): StoredSessionSnapshot? = null
                override fun currentAccessToken(): String? = acc
                override fun currentRefreshToken(): String? = ref
                override fun saveTokensAndUser(
                    accessToken: String,
                    refreshToken: String,
                    expiresInSeconds: Long,
                    user: UserProfile,
                    selectedHomeId: Long?,
                    originUrl: String
                ) {
                    acc = accessToken
                    ref = refreshToken
                }
                override fun updateUserAndSelectedHome(user: UserProfile, selectedHomeId: Long?) = Unit
                override fun updateSelectedHome(selectedHomeId: Long?) = Unit
                override fun clear() {
                    acc = null
                    ref = null
                }
            }
            val authRepo = AuthRepositoryImpl(
                authApi = authApi,
                tokenStore = tokenStore,
                ioDispatcher = dispatcher,
                fcmTokenProvider = { fcmRepo.currentCachedToken() }
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"success":true,"code":200,"data":null}"""))
            authRepo.logout(logoutAll = false)
            val logoutReq = server.takeRequest()
            assertEquals("/smarthome/api/v1/auth/logout", logoutReq.path)
            assertTrue(logoutReq.body.readUtf8().contains("\"fcm_token\":\"fcm_sample_token_123456\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `parses Backend FirebaseFcmPushClient data payload and classifies intrusion vs environmental warning`() {
        val intrusionData = mapOf(
            "event_type" to "SECURITY_ALERT",
            "alert_id" to "42",
            "home_id" to "1",
            "home_name" to "Nhà Nhóm 9 - HUST",
            "device_id" to "693e7653-6dd2-4799-94bc-7e65fa8d4356",
            "device_name" to "Node an ninh",
            "alert_type" to "INTRUSION_MOTION",
            "severity" to "CRITICAL",
            "status" to "ACTIVE",
            "is_cleared" to "false",
            "message" to "Phát hiện chuyển động khi nhà ở chế độ AWAY",
            "created_at" to "2026-12-23T01:00:00Z"
        )
        val parsed = FcmAlertPayloadParser.parse(intrusionData)
        assertNotNull(parsed)
        assertFalse(parsed!!.isCleared)
        assertEquals(1L, parsed.event.homeId)
        assertEquals(AlertSeverityLevel.CRITICAL, parsed.event.severity)

        val detector = IntrusionAlertDetector(dedupWindowMs = 12_000L, clockMs = { 5_000_000L })
        val outcome = detector.classifyAlertEvent(parsed.event, canSilenceDevice = true)
        assertTrue(outcome is AlertEvaluationOutcome.UrgentAlarm)
        val alarm = (outcome as AlertEvaluationOutcome.UrgentAlarm).alarm
        assertEquals("Cảnh báo đột nhập!", alarm.title)
        assertTrue(alarm.message.contains("chế độ Vắng nhà"))

        val envWarn = FcmAlertPayloadParser.parse(
            mapOf(
                "event_type" to "SECURITY_ALERT",
                "home_id" to "1",
                "device_id" to "node-a-id",
                "alert_type" to "HIGH_TEMPERATURE",
                "severity" to "WARNING",
                "is_cleared" to "false",
                "message" to "Nhiệt độ phòng vượt 38°C"
            )
        )!!
        val envOutcome = detector.classifyAlertEvent(envWarn.event, canSilenceDevice = true)
        assertTrue(envOutcome is AlertEvaluationOutcome.AdvisoryNotification)
        assertEquals("Cảnh báo nhiệt độ cao", (envOutcome as AlertEvaluationOutcome.AdvisoryNotification).title)

        val cleared = FcmAlertPayloadParser.parse(intrusionData + ("is_cleared" to "true"))!!
        assertTrue(cleared.isCleared)
    }

    @Test
    fun `redacts fcm_token in HTTP debug logs`() {
        val raw = """{"refresh_token":"ref123","fcm_token":"dXYZ_secret_fcm_token_999"}"""
        val scrubbed = RedactingLoggingInterceptor.redactSensitiveJsonFields(raw)
        assertFalse(scrubbed.contains("dXYZ_secret_fcm_token_999"))
        assertTrue(scrubbed.contains("\"fcm_token\":\"<REDACTED>\""))
    }
}
