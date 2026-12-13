package vn.edu.hust.smarthome

import java.time.Instant
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.hust.smarthome.data.remote.SmartHomeJson
import vn.edu.hust.smarthome.data.remote.dto.ApiResponseDto
import vn.edu.hust.smarthome.data.remote.dto.AuthTokenResponseDto
import vn.edu.hust.smarthome.data.remote.dto.DeviceResponseDto
import vn.edu.hust.smarthome.data.remote.dto.LogoutRequestDto
import vn.edu.hust.smarthome.data.remote.dto.PatchDeviceRequestDto
import vn.edu.hust.smarthome.data.remote.mapper.toDomain
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SystemRole

class DtoAndTelemetryMapperTest {

    @Test
    fun `deserializes register 201 envelope with omitted null error and trace_id`() {
        val rawJson = """
            {
              "code": 201,
              "data": {
                "token_type": "Bearer",
                "access_token": "sample_access_jwt_redacted",
                "refresh_token": "sample_refresh_opaque_redacted",
                "expires_in_seconds": 900,
                "user": {
                  "id": 42,
                  "username": "qa_student",
                  "email": "qa@hust.edu.vn",
                  "full_name": "QA Student",
                  "system_role": "ROLE_USER",
                  "is_active": true,
                  "created_at": "2026-12-14T00:35:00Z",
                  "homes": []
                }
              },
              "message": "Đăng ký thành công",
              "success": true,
              "timestamp": "2026-12-14T00:35:00Z"
            }
        """.trimIndent()

        val decoded = SmartHomeJson.decodeFromString(
            ApiResponseDto.serializer(AuthTokenResponseDto.serializer()),
            rawJson
        )

        assertTrue(decoded.success)
        assertEquals(201, decoded.code)
        assertNull(decoded.error)
        assertNull(decoded.traceId)
        val user = decoded.data!!.user.toDomain()
        assertEquals(42L, user.id)
        assertEquals(SystemRole.ROLE_USER, user.systemRole)
        assertTrue(user.homes.isEmpty())
        assertFalse(user.canCreateOrEditDevice(1L))
        assertFalse(user.canDeleteDevice(1L))
    }

    @Test
    fun `deserializes void envelope with explicit null data`() {
        val rawJson = """
            {
              "code": 200,
              "data": null,
              "message": "Đăng xuất thành công",
              "success": true,
              "timestamp": "2026-12-14T00:36:00Z"
            }
        """.trimIndent()

        val decoded = SmartHomeJson.decodeFromString(
            ApiResponseDto.serializer(JsonElement.serializer()),
            rawJson
        )
        assertTrue(decoded.success)
        assertEquals(200, decoded.code)
    }

    @Test
    fun `outgoing PatchDeviceRequest omits null keys while LogoutRequest preserves explicit false`() {
        val patch = PatchDeviceRequestDto(roomId = null, clearRoom = true, name = "Cảm biến phòng khách")
        val patchJson = SmartHomeJson.encodeToString(PatchDeviceRequestDto.serializer(), patch)
        assertTrue(patchJson.contains("\"clear_room\":true"))
        assertTrue(patchJson.contains("\"name\":\"Cảm biến phòng khách\""))
        assertFalse(patchJson.contains("room_id"))
        assertFalse(patchJson.contains("tb_device_id"))

        val logout = LogoutRequestDto(refreshToken = "opaque_rt_sample", logoutAll = false)
        val logoutJson = SmartHomeJson.encodeToString(LogoutRequestDto.serializer(), logout)
        assertTrue(logoutJson.contains("\"logout_all\":false"))
        assertTrue(logoutJson.contains("\"refresh_token\":\"opaque_rt_sample\""))
    }

    @Test
    fun `node A ENVIRONMENT mapper never coerces missing or null sensors to zero`() {
        val now = Instant.parse("2026-12-14T00:40:00Z")
        val faultyNodeJson = """
            {
              "id": "node-a",
              "home_id": 1,
              "room_id": 10,
              "room_name": "Phòng Khách",
              "name": "Node A Môi Trường",
              "tb_device_id": "tb-node-a-uuid",
              "tb_device_name": "HUST-Node-A",
              "device_type": "ENVIRONMENT",
              "connection_status": "ONLINE",
              "client_attributes": {
                "node_id": "node-a",
                "env": "REAL",
                "temp_sensor": "DHT11",
                "light_sensor": "BH1750",
                "firmware_version": "1.2.0",
                "tls_enabled": true
              },
              "latest_telemetry": {
                "temperature_c": null,
                "lamp_on": true,
                "fan_on": false,
                "device_mode": "AUTO",
                "sensor_health": "FAULT",
                "uptime_ms": 185000
              },
              "last_telemetry_ts": "2026-12-14T00:39:55Z"
            }
        """.trimIndent()

        val dto = SmartHomeJson.decodeFromString(DeviceResponseDto.serializer(), faultyNodeJson)
        val domain = dto.toDomain(now = now)

        assertEquals(DeviceType.ENVIRONMENT, domain.deviceType)
        assertEquals(ConnectionStatus.ONLINE, domain.connectionStatus)
        assertFalse(domain.isTelemetryStale)
        assertEquals("DHT11", domain.attributes.tempSensor)
        assertEquals(true, domain.attributes.tlsEnabled)

        val env = domain.environmentTelemetry
        assertNotNull(env)
        assertNull("Missing/null temperature_c MUST NOT be coerced to 0.0", env!!.temperatureC)
        assertNull("Omitted humidity_pct MUST NOT be coerced to 0.0", env.humidityPct)
        assertNull("Omitted light_lux MUST NOT be coerced to 0.0", env.lightLux)
        assertNull(env.lightRaw)
        assertEquals(true, env.lampOn)
        assertEquals(false, env.fanOn)
        assertEquals("AUTO", env.mode)
        assertEquals(SensorHealth.FAULT, env.sensorHealth)
        assertEquals(185000L, env.uptimeMs)
    }

    @Test
    fun `node B SECURITY mapper reads telemetry with client_attributes fallback and detects stale timestamps`() {
        val now = Instant.parse("2026-12-14T01:00:00Z")
        val nodeBJson = """
            {
              "id": "node-b",
              "home_id": 1,
              "room_id": 11,
              "room_name": "Cửa Ra Vào",
              "name": "Node B An Ninh",
              "tb_device_id": "tb-node-b-uuid",
              "tb_device_name": "HUST-Node-B",
              "device_type": "SECURITY",
              "connection_status": "OFFLINE",
              "client_attributes": {
                "node_id": "node-b",
                "security_mode": "AWAY",
                "servo_angle": 90
              },
              "latest_telemetry": {
                "motion_detected": true,
                "alarm_on": true,
                "event_type": "alarm_triggered",
                "trigger_source": "edge_rule",
                "uptime_ms": 99000
              },
              "last_telemetry_ts": "2026-12-14T00:50:00Z"
            }
        """.trimIndent()

        val domain = SmartHomeJson.decodeFromString(DeviceResponseDto.serializer(), nodeBJson).toDomain(now = now)
        assertEquals(DeviceType.SECURITY, domain.deviceType)
        assertEquals(ConnectionStatus.OFFLINE, domain.connectionStatus)
        assertTrue("10-minute old telemetry must be flagged stale", domain.isTelemetryStale)

        val sec = domain.securityTelemetry
        assertNotNull(sec)
        assertEquals("AWAY", sec!!.securityMode)
        assertEquals(true, sec.motionDetected)
        assertEquals(true, sec.alarmOn)
        assertEquals(90, sec.servoAngle)
        assertEquals("alarm_triggered", sec.eventType)
        assertEquals("edge_rule", sec.triggerSource)
    }

    @Test
    fun `user RBAC matrix matches OWNER ADMIN MEMBER and ROLE_ADMIN rules`() {
        val rawUser = """
            {
              "id": 7,
              "username": "home_user",
              "email": "user@hust.edu.vn",
              "full_name": "Home User",
              "system_role": "ROLE_USER",
              "is_active": true,
              "homes": [
                {"home_id": 1, "home_name": "Home Owner", "home_role": "OWNER"},
                {"home_id": 2, "home_name": "Home Admin", "home_role": "ADMIN"},
                {"home_id": 3, "home_name": "Home Member", "home_role": "MEMBER"}
              ]
            }
        """.trimIndent()

        val user = SmartHomeJson.decodeFromString(
            vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto.serializer(),
            rawUser
        ).toDomain()

        assertEquals(HomeRole.OWNER, user.homes[0].homeRole)
        assertTrue(user.canCreateOrEditDevice(1L))
        assertTrue(user.canDeleteDevice(1L))

        assertTrue(user.canCreateOrEditDevice(2L))
        assertFalse("Home ADMIN cannot delete devices (only OWNER or ROLE_ADMIN)", user.canDeleteDevice(2L))

        assertFalse("Home MEMBER is strictly read-only", user.canCreateOrEditDevice(3L))
        assertFalse(user.canDeleteDevice(3L))
    }
}
