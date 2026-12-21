package vn.edu.hust.smarthome

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.core.result.NetworkResult
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.api.SmartHomeDeviceApi
import vn.edu.hust.smarthome.data.remote.mapper.buildRpcParamsJson
import vn.edu.hust.smarthome.data.remote.mapper.normalizeRpcSchema
import vn.edu.hust.smarthome.data.remote.mapper.parseRpcManifest
import vn.edu.hust.smarthome.data.repository.DeviceRepositoryImpl
import vn.edu.hust.smarthome.domain.model.RpcCommandStatus
import vn.edu.hust.smarthome.domain.model.RpcMinRole
import vn.edu.hust.smarthome.domain.model.RpcParamValidator
import vn.edu.hust.smarthome.domain.model.SduiComponentType
import vn.edu.hust.smarthome.ui.components.SduiBindingResolver
import vn.edu.hust.smarthome.ui.components.formatSduiDisplayValue

/**
 * Contract tests for `GET /devices/rpc/support` + `POST /devices/rpc/command`
 * against the manifest shape published in `docs/schemas/examples/{env,sec}-node-v1.rpc-manifest.json`
 * on `origin/smarthome-backend`.
 */
class RpcSduiManifestTest {

    private lateinit var server: MockWebServer
    private lateinit var repo: DeviceRepositoryImpl

    private val secManifestJson = """
        {
          "schema_version": "1.0",
          "identity": {"model_code": "SEC_NODE_V1", "device_type": "SECURITY",
                       "firmware_title": "smarthome-sec-node", "firmware_version": "1.0.0"},
          "rpc_methods": [
            {"method": "setSecurityMode", "aliases": ["setMode"], "visibility": "public", "min_role": "MEMBER",
             "params_schema": {"type": "object", "required": ["mode"], "additionalProperties": false,
               "properties": {"mode": {"type": "string", "enum": ["HOME", "AWAY"]}}}},
            {"method": "silenceAlarm", "visibility": "public", "min_role": "MEMBER",
             "params_schema": {"type": "object", "additionalProperties": false}},
            {"method": "setServoAngle", "aliases": ["setServo"], "visibility": "public", "min_role": "MEMBER",
             "params_schema": {"type": "object", "required": ["angle"],
               "properties": {"angle": {"type": "integer", "minimum": 0, "maximum": 90}}}},
            {"method": "setAlarm", "visibility": "public", "min_role": "ADMIN",
             "params_schema": {"type": "object", "required": ["enabled"],
               "properties": {"enabled": {"type": "boolean"}}}},
            {"method": "getState", "visibility": "internal", "min_role": "MEMBER"}
          ],
          "sdui": {"version": 1, "sections": [
            {"id": "security_status", "title": "Trạng thái an ninh", "components": [
              {"id": "motion_status", "type": "display", "label": "PIR", "binding": "telemetry.motion_detected"}
            ]},
            {"id": "security_controls", "title": "Điều khiển an ninh", "components": [
              {"id": "security_mode_select", "type": "select", "label": "Chế độ an ninh",
               "binding": "telemetry.security_mode", "rpc_method": "setSecurityMode", "param_key": "mode",
               "options": [{"value": "HOME", "label": "Ở nhà"}, {"value": "AWAY", "label": "Ra ngoài"}]},
              {"id": "silence_alarm_btn", "type": "button", "label": "Tắt còi", "rpc_method": "silenceAlarm",
               "confirm_message": "Xác nhận?"},
              {"id": "servo_slider", "type": "slider", "label": "Góc cửa", "unit": "deg",
               "binding": "telemetry.servo_angle", "rpc_method": "setServoAngle", "param_key": "angle",
               "min": 0, "max": 90, "step": 5, "presets": [0, 45, 90]},
              {"id": "alarm_switch", "type": "switch", "label": "Còi", "binding": "telemetry.alarm_on",
               "rpc_method": "setAlarm", "param_key": "enabled"},
              {"id": "debug_btn", "type": "button", "label": "Debug", "rpc_method": "getState"}
            ]},
            {"id": "admin_only", "title": "Nâng cao", "min_role": "ADMIN", "components": [
              {"id": "thresholds_form", "type": "form", "label": "Ngưỡng", "rpc_method": "setAlarm",
               "fields": [{"param_key": "light_on_lux", "input_type": "number", "label": "Bật đèn",
                           "binding": "attributes.client.light_on_lux", "min": 0, "max": 150000}]}
            ]}
          ]}
        }
    """.trimIndent()

    private val envThresholdsMethodJson = """
        {"rpc_methods": [{"method": "setThresholds", "visibility": "public", "min_role": "ADMIN",
          "params_schema": {"type": "object", "minProperties": 1, "properties": {
            "light_on_lux": {"type": "number", "minimum": 0.0, "maximum": 150000.0},
            "light_off_lux": {"type": "number", "minimum": 0.0, "maximum": 150000.0}}},
          "cross_field_rules": [{"rule_id": "light_hysteresis", "left_field": "light_on_lux", "op": "lt",
            "right_field": "light_off_lux", "message": "Ngưỡng bật đèn phải nhỏ hơn ngưỡng tắt đèn"}]}]}
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/smarthome/api/v1/"))
            .client(
                OkHttpClient.Builder()
                    .addNetworkInterceptor(
                        vn.edu.hust.smarthome.data.remote.interceptor.NoReplayOnRequestTimeoutInterceptor()
                    )
                    .build()
            )
            .addConverterFactory(SmartHomeJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmartHomeDeviceApi::class.java)
        repo = DeviceRepositoryImpl(deviceApi = api)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun secManifest() =
        parseRpcManifest(SmartHomeJson.parseToJsonElement(secManifestJson).jsonObject)

    @Test
    fun parser_readsIdentityMethodsAndSduiComponents() {
        val m = secManifest()
        assertEquals("SEC_NODE_V1", m.modelCode)
        assertEquals(5, m.methods.size)
        assertEquals("setSecurityMode", m.findMethod("setMode")?.method)
        assertTrue(m.findMethod("getState")!!.isInternal)
        assertEquals(RpcMinRole.ADMIN, m.findMethod("setAlarm")!!.minRole)

        val slider = m.sections[1].components.first { it.id == "servo_slider" }
        assertEquals(SduiComponentType.SLIDER, slider.type)
        assertEquals(listOf(0.0, 45.0, 90.0), slider.presets)
        assertEquals(90.0, slider.max)
        assertEquals("integer", m.findMethod("setServoAngle")!!.params["angle"]!!.type)
    }

    @Test
    fun visibleSections_filtersAdminSectionsAndInternalMethods() {
        val m = secManifest()
        val member = m.visibleSections(isHomeAdmin = false)
        assertEquals(listOf("security_status", "security_controls"), member.map { it.id })
        assertFalse(member[1].components.any { it.id == "debug_btn" })
        assertFalse(m.canInvoke("setAlarm", isHomeAdmin = false))
        assertTrue(m.canInvoke("setSecurityMode", isHomeAdmin = false))
        assertFalse(m.canInvoke("getState", isHomeAdmin = true))

        val admin = m.visibleSections(isHomeAdmin = true)
        assertEquals(3, admin.size)
    }

    @Test
    fun validator_enforcesEnumIntegerBoundsAndLtCrossFieldRule() {
        val m = secManifest()
        assertNull(RpcParamValidator.validate(m.findMethod("setServoAngle")!!, mapOf("angle" to 45)))
        assertNotNull(RpcParamValidator.validate(m.findMethod("setServoAngle")!!, mapOf("angle" to 120)))
        assertNotNull(RpcParamValidator.validate(m.findMethod("setServoAngle")!!, mapOf("angle" to 12.5)))
        assertNotNull(RpcParamValidator.validate(m.findMethod("setSecurityMode")!!, mapOf("mode" to "PARTY")))
        assertNotNull(RpcParamValidator.validate(m.findMethod("setSecurityMode")!!, emptyMap()))

        val env = parseRpcManifest(SmartHomeJson.parseToJsonElement(envThresholdsMethodJson).jsonObject)
        val thresholds = env.findMethod("setThresholds")!!
        assertEquals(
            "Ngưỡng bật đèn phải nhỏ hơn ngưỡng tắt đèn",
            RpcParamValidator.validate(thresholds, mapOf("light_on_lux" to 200.0, "light_off_lux" to 150.0))
        )
        assertNull(RpcParamValidator.validate(thresholds, mapOf("light_on_lux" to 100.0, "light_off_lux" to 150.0)))
    }

    @Test
    fun paramsJson_emitsWholeNumbersForIntegerParams() {
        val m = secManifest()
        val json = buildRpcParamsJson(m.findMethod("setServoAngle"), mapOf("angle" to 45.0))
        assertEquals("45", json["angle"]!!.jsonPrimitive.content)
        assertEquals(45L, json["angle"]!!.jsonPrimitive.long)

        val boolJson = buildRpcParamsJson(m.findMethod("setAlarm"), mapOf("enabled" to true))
        assertEquals(JsonPrimitive(true), boolJson["enabled"])
    }

    @Test
    fun normalizeRpcSchema_acceptsObjectOrJsonString() {
        val obj = SmartHomeJson.parseToJsonElement(secManifestJson)
        assertNotNull(normalizeRpcSchema(obj))
        assertNotNull(normalizeRpcSchema(JsonPrimitive(secManifestJson)))
        assertNull(normalizeRpcSchema(JsonPrimitive("")))
        assertNull(normalizeRpcSchema(JsonObject(emptyMap())))
    }

    @Test
    fun bindingResolver_andDisplayFormatting_neverCoerceNullToZero() {
        val resolver = SduiBindingResolver(
            telemetry = mapOf("motion_detected" to "true", "light_raw" to "812", "servo_angle" to "45"),
            clientAttributes = mapOf("light_on_lux" to "120"),
            sharedAttributes = emptyMap()
        )
        assertEquals("120", resolver.resolve("attributes.client.light_on_lux"))
        assertEquals(true, resolver.resolveBoolean("telemetry.motion_detected"))
        assertNull(resolver.resolve("telemetry.temperature_c"))

        val m = secManifest()
        val motion = m.sections[0].components[0]
        assertEquals("Có chuyển động", formatSduiDisplayValue(motion, resolver.resolve(motion.binding), false))

        val light = motion.copy(binding = "telemetry.light_lux", fallbackBinding = "telemetry.light_raw", unit = "lux", nullText = "N/A")
        val (raw, usedFallback) = resolver.resolveWithFallback(light.binding, light.fallbackBinding)
        assertTrue(usedFallback)
        assertEquals("812 mức sáng", formatSduiDisplayValue(light, raw, usedFallback))
        assertEquals("N/A", formatSduiDisplayValue(light, null, false))
    }

    @Test
    fun repository_rpcSupportAndCommand_matchLiveBackendContract() = runTest {
        val schemaAsString = SmartHomeJson.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(secManifestJson))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"code":200,"data":{"device_id":"dev-b","model_code":"SEC_NODE_V1",
                   "ota_package_id":"ota-1","firmware_title":"smarthome-sec-node","firmware_version":"1.0.0",
                   "manifest_hash":"abc","rpc_schema":$schemaAsString}}"""
            )
        )
        val support = repo.getRpcSupport("dev-b")
        assertTrue(support is NetworkResult.Success)
        val manifest = (support as NetworkResult.Success).data.manifest
        val req1 = server.takeRequest()
        assertEquals("/smarthome/api/v1/devices/rpc/support?device_id=dev-b", req1.path)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":true,"code":200,"data":{"control_log_id":7,"device_id":"dev-b","method":"setServoAngle",
                   "status":"APPLIED","request_params":{"angle":45},
                   "response_payload":{"success":true,"reason":"none","security_mode":"HOME","motion_detected":false,
                                       "alarm_on":false,"servo_angle":45},
                   "latency_ms":412,"executed_at":"2026-12-21T17:20:00+07:00"}}"""
            )
        )
        val cmd = repo.sendRpcCommand("dev-b", "setServoAngle", mapOf("angle" to 45.0), manifest.findMethod("setServoAngle"))
        assertTrue(cmd is NetworkResult.Success)
        val result = (cmd as NetworkResult.Success).data
        assertEquals(RpcCommandStatus.APPLIED, result.status)
        assertEquals(45, result.reportedSecurity?.servoAngle)
        assertNull(result.rejectReason)
        val req2 = server.takeRequest()
        assertEquals("POST", req2.method)
        val body = SmartHomeJson.parseToJsonElement(req2.body.readUtf8()).jsonObject
        assertEquals("dev-b", body["device_id"]!!.jsonPrimitive.content)
        assertEquals("setServoAngle", body["method"]!!.jsonPrimitive.content)
        assertEquals("45", body["params"]!!.jsonObject["angle"]!!.jsonPrimitive.content)

        server.enqueue(
            MockResponse().setResponseCode(404).setBody(
                """{"success":false,"code":404,"data":null,"error":"Không tìm thấy rpc_schema cho thiết bị dev-a"}"""
            )
        )
        val missing = repo.getRpcSupport("dev-a")
        assertTrue(missing is NetworkResult.Error && missing.error is AppError.NotFound)

        server.enqueue(
            MockResponse().setResponseCode(408).setBody(
                """{"success":false,"code":408,"data":null,"error":"Thiết bị không phản hồi lệnh setServoAngle"}"""
            )
        )
        val timeout = repo.sendRpcCommand("dev-b", "setServoAngle", mapOf("angle" to 0), manifest.findMethod("setServoAngle"))
        assertTrue(timeout is NetworkResult.Error)
        assertEquals("Thiết bị không phản hồi lệnh setServoAngle", (timeout as NetworkResult.Error).error.userMessage)
        // Regression: OkHttp must NOT silently replay the POST on HTTP 408 (would execute the RPC twice).
        assertEquals(4, server.requestCount)

        // Live api.taika.id.vn answers rpc errors as HTTP 200 + {"success":false,"code":404|408}.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"success":false,"code":404,"data":null,"error":"Không tìm thấy rpc_schema cho thiết bị dev-a"}"""
            )
        )
        val missing200 = repo.getRpcSupport("dev-a")
        assertTrue(missing200 is NetworkResult.Error && missing200.error is AppError.NotFound)
    }
}
