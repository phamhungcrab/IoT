package vn.edu.hust.smarthome

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.dto.ProvisionedDeviceCredentialsResponseDto
import vn.edu.hust.smarthome.data.remote.interceptor.RedactingLoggingInterceptor
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.domain.model.TelemetryAttributeScope
import vn.edu.hust.smarthome.domain.model.TelemetryHistoryAgg
import vn.edu.hust.smarthome.domain.model.applyLiveLifecycle
import vn.edu.hust.smarthome.domain.model.applyLiveTelemetry

class TelemetryAndAttributesApiTest {

    private lateinit var server: MockWebServer
    private lateinit var repo: DeviceRepositoryImpl

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/smarthome/api/v1/"))
            .client(OkHttpClient())
            .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmartHomeDeviceApi::class.java)
        repo = DeviceRepositoryImpl(deviceApi = api)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getTelemetryHistory_parsesSeriesAndSendsExactQueryParams() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "success": true,
                      "message": "OK",
                      "data": {
                        "device_id": "dev-1",
                        "tb_device_id": "tb-1",
                        "start_ts": "2026-12-20T00:00:00Z",
                        "end_ts": "2026-12-20T01:00:00Z",
                        "agg": "AVG",
                        "interval_ms": 60000,
                        "series": {
                          "temperature_c": [
                            {"ts": "2026-12-20T00:05:00Z", "value": 26.8},
                            {"ts": "2026-12-20T00:10:00Z", "value": 27.1}
                          ]
                        }
                      }
                    }
                    """.trimIndent()
                )
        )

        val res = repo.getTelemetryHistory(
            deviceId = "dev-1",
            keys = "temperature_c",
            startTsIso = "2026-12-20T00:00:00Z",
            endTsIso = "2026-12-20T01:00:00Z",
            intervalMs = 60_000L,
            agg = TelemetryHistoryAgg.AVG
        )
        assertTrue(res is NetworkResult.Success)
        val data = (res as NetworkResult.Success).data
        assertEquals("dev-1", data.deviceId)
        assertEquals("AVG", data.agg)
        assertEquals(2, data.series["temperature_c"]?.size)
        assertEquals(27.1, data.series["temperature_c"]?.get(1)?.numericValue ?: 0.0, 0.001)

        val req = server.takeRequest()
        assertTrue(req.path!!.startsWith("/smarthome/api/v1/devices/dev-1/telemetry/history?"))
        assertTrue(req.path!!.contains("agg=AVG"))
        assertTrue(req.path!!.contains("interval_ms=60000"))
    }

    @Test
    fun getLatestTelemetryAndAttributes_parseCorrectly() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "success": true,
                  "message": "OK",
                  "data": {
                    "device_id": "dev-1",
                    "source": "LOCAL_READ_MODEL",
                    "last_telemetry_ts": "2026-12-20T05:00:00Z",
                    "values": {"temperature_c": 28.4, "humidity_pct": 63.0}
                  }
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "success": true,
                  "message": "OK",
                  "data": {
                    "device_id": "dev-1",
                    "scope": "SERVER_SCOPE",
                    "attributes": {"active": true, "lastActivityTime": 1766164000000}
                  }
                }
                """.trimIndent()
            )
        )

        val latestRes = repo.getLatestTelemetry("dev-1", refresh = false) as NetworkResult.Success
        assertEquals("LOCAL_READ_MODEL", latestRes.data.source)
        assertEquals(28.4, latestRes.data.environmentTelemetry?.temperatureC ?: 0.0, 0.001)

        val attrRes = repo.getDeviceAttributes("dev-1", scope = TelemetryAttributeScope.SERVER_SCOPE) as NetworkResult.Success
        assertEquals("SERVER_SCOPE", attrRes.data.scope)
        assertEquals("true", attrRes.data.attributes["active"])
    }

    @Test
    fun provisionedCredentials_wsUrl_andRedaction() {
        val dto = SmartHomeJson.decodeFromString(
            ProvisionedDeviceCredentialsResponseDto.serializer(),
            """{"device_id":"d1","tb_device_id":"t1","serial_number":"node-a","model_code":"ENV_NODE_V1","device_type":"ENVIRONMENT","mqtt_host":"broker","mqtt_port":8883,"mqtt_scheme":"tls","access_token":"tok"}"""
        )
        assertEquals("tls", dto.toDomain().mqttScheme)

        assertEquals(
            "wss://api.taika.id.vn/smarthome/ws",
            EndpointSettings(AppEnvironment.PRODUCTION).wsUrl
        )
        assertEquals(
            "ws://100.72.238.14:8090/smarthome/ws",
            EndpointSettings(AppEnvironment.DEVELOPMENT).wsUrl
        )

        val scrubbed = RedactingLoggingInterceptor.redactSensitiveJsonFields(
            """{"wifi_ssid":"Lab","wifi_password":"my-wifi-secret","access_token":"abc"}"""
        )
        assertTrue(!scrubbed.contains("my-wifi-secret"))
        assertTrue(scrubbed.contains("\"<REDACTED>\""))

        val defaultKeys = vn.edu.hust.smarthome.ui.screens.devicedetail.DeviceDetailViewModel
            .resolveHistoryKeysForDevice(null)
        assertTrue(defaultKeys.contains("temperature_c"))
        assertTrue(defaultKeys.contains("light_lux"))
    }

    @Test
    fun consumerFormatters_andHistoryMetricLabels_coverLiveFirmwareValues() {
        assertEquals(
            "Hết chuyển động",
            vn.edu.hust.smarthome.ui.components.formatSecurityEvent("motion_cleared")
        )
        assertEquals(
            "0.8 lux",
            vn.edu.hust.smarthome.ui.components.formatLightLux(0.8)
        )
        assertEquals(
            "145 lux",
            vn.edu.hust.smarthome.ui.components.formatLightLux(145.4)
        )
        assertEquals(
            "Chuyển động",
            vn.edu.hust.smarthome.ui.components.metricLabelForKey("motion_detected")
        )
        assertEquals(
            "Còi báo động",
            vn.edu.hust.smarthome.ui.components.metricLabelForKey("alarm_on")
        )

        val offlineNodeB = vn.edu.hust.smarthome.domain.model.SmartDevice(
            id = "node-b-id",
            homeId = 1L,
            roomId = null,
            roomName = null,
            name = "Node B An Ninh",
            tbDeviceId = "tb-b",
            tbDeviceName = "node-b",
            deviceType = vn.edu.hust.smarthome.domain.model.DeviceType.SECURITY,
            connectionStatus = vn.edu.hust.smarthome.domain.model.ConnectionStatus.OFFLINE,
            attributes = vn.edu.hust.smarthome.domain.model.DeviceAttributes(
                null, null, null, null, null, null, null, null, emptyMap()
            ),
            environmentTelemetry = null,
            securityTelemetry = null,
            rawTelemetry = emptyMap(),
            lastTelemetryTs = null,
            lastSeenAt = null,
            createdAt = null,
            updatedAt = null,
            isTelemetryStale = true
        )
        val liveEvent = vn.edu.hust.smarthome.domain.model.LiveTelemetryEvent(
            eventType = "TELEMETRY",
            homeId = 1L,
            roomId = null,
            deviceId = "node-b-id",
            tbDeviceId = "tb-b",
            ts = "2026-12-20T21:33:47+07:00",
            rawValues = mapOf("motion_detected" to "true"),
            environmentTelemetry = null,
            securityTelemetry = vn.edu.hust.smarthome.domain.model.SecurityTelemetry(
                securityMode = "HOME",
                motionDetected = true,
                alarmOn = false,
                servoAngle = 0,
                eventType = "motion_detected",
                triggerSource = "pir",
                uptimeMs = 120_000L
            )
        )
        val promotedOnline = offlineNodeB.applyLiveTelemetry(liveEvent)
        assertEquals(
            vn.edu.hust.smarthome.domain.model.ConnectionStatus.ONLINE,
            promotedOnline.connectionStatus
        )
        assertEquals(false, promotedOnline.isTelemetryStale)

        val backOffline = promotedOnline.applyLiveLifecycle(
            vn.edu.hust.smarthome.domain.model.LiveLifecycleEvent(
                eventType = "LIFECYCLE",
                homeId = 1L,
                roomId = null,
                deviceId = "node-b-id",
                tbDeviceId = "tb-b",
                connectionStatus = vn.edu.hust.smarthome.domain.model.ConnectionStatus.OFFLINE,
                lastSeenAt = "2026-12-20T21:35:00+07:00",
                ts = "2026-12-20T21:35:00+07:00"
            )
        )
        assertEquals(
            vn.edu.hust.smarthome.domain.model.ConnectionStatus.OFFLINE,
            backOffline.connectionStatus
        )
    }
}
