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
    fun `user RBAC matrix matches Backend v2 ADMIN MEMBER legacy OWNER and unknown enum fallback`() {
        val rawUser = """
            {
              "id": 7,
              "username": "home_user",
              "email": "user@hust.edu.vn",
              "full_name": "Home User",
              "system_role": "ROLE_USER",
              "is_active": true,
              "homes": [
                {"home_id": 1, "home_name": "Legacy Owner Home", "home_role": "OWNER"},
                {"home_id": 2, "home_name": "Home Admin", "home_role": "ADMIN"},
                {"home_id": 3, "home_name": "Home Member", "home_role": "MEMBER"},
                {"home_id": 4, "home_name": "Future Role Home", "home_role": "GUEST_VIEWER"}
              ]
            }
        """.trimIndent()

        val user = SmartHomeJson.decodeFromString(
            vn.edu.hust.smarthome.data.remote.dto.UserProfileResponseDto.serializer(),
            rawUser
        ).toDomain()

        assertEquals(HomeRole.OWNER, user.homes[0].homeRole)
        assertTrue(user.homes[0].homeRole.isHomeAdmin)
        assertTrue(user.canCreateOrEditDevice(1L))
        assertTrue(user.canDeleteDevice(1L))
        assertTrue(user.canControlDevice(1L))

        assertEquals(HomeRole.ADMIN, user.homes[1].homeRole)
        assertTrue(user.homes[1].homeRole.isHomeAdmin)
        assertTrue(user.homes[1].canWriteDevices)
        assertTrue(user.homes[1].canDeleteDevices)
        assertTrue("Backend v2 Home ADMIN (Chủ nhà) can create/edit/control/delete devices", user.canCreateOrEditDevice(2L))
        assertTrue("Backend v2 Home ADMIN (Chủ nhà) can delete devices", user.canDeleteDevice(2L))
        assertTrue(user.canControlDevice(2L))

        assertEquals(HomeRole.MEMBER, user.homes[2].homeRole)
        assertFalse(user.homes[2].homeRole.isHomeAdmin)
        assertFalse("Home MEMBER cannot write devices", user.canCreateOrEditDevice(3L))
        assertFalse("Home MEMBER cannot delete devices", user.canDeleteDevice(3L))
        assertFalse(user.canControlDevice(3L))

        assertEquals(HomeRole.UNKNOWN, user.homes[3].homeRole)
        assertFalse(user.homes[3].homeRole.isHomeAdmin)
        assertFalse(user.canCreateOrEditDevice(4L))
        assertFalse(user.canDeleteDevice(4L))
    }

    @Test
    fun `DeviceResponseDto maps Backend v2 DeviceType OTHER unknown enum fallback and X509 provisioning metadata`() {
        val otherDeviceJson = """
            {
              "id": "x509-node-other",
              "home_id": 2,
              "room_id": 15,
              "room_name": "Phòng Làm Việc",
              "name": "Cổng Zigbee X509",
              "tb_device_id": "tb-zigbee-1",
              "tb_device_name": "HUST-Zigbee-1",
              "device_type": "OTHER",
              "connection_status": "ONLINE",
              "serial_number": "SN-ESP32-2026-009",
              "model_code": "HUST-GW-V2",
              "cert_serial_number": "04A8F19C22B0",
              "provisioned_at": "2026-12-15T10:20:30Z"
            }
        """.trimIndent()

        val otherDomain = SmartHomeJson.decodeFromString(DeviceResponseDto.serializer(), otherDeviceJson).toDomain()
        assertEquals(DeviceType.OTHER, otherDomain.deviceType)
        assertEquals("SN-ESP32-2026-009", otherDomain.serialNumber)
        assertEquals("HUST-GW-V2", otherDomain.modelCode)
        assertEquals("04A8F19C22B0", otherDomain.certSerialNumber)
        assertEquals("2026-12-15T10:20:30Z", otherDomain.provisionedAt)

        val unknownTypeJson = """
            {
              "id": "future-node",
              "home_id": 2,
              "name": "Thiết bị Thế hệ Mới",
              "tb_device_id": "tb-future-1",
              "tb_device_name": "Future1",
              "device_type": "ENERGY_METER_V3",
              "connection_status": "SLEEPING"
            }
        """.trimIndent()
        val unknownDomain = SmartHomeJson.decodeFromString(DeviceResponseDto.serializer(), unknownTypeJson).toDomain()
        assertEquals(DeviceType.UNKNOWN, unknownDomain.deviceType)
        assertEquals(ConnectionStatus.UNKNOWN, unknownDomain.connectionStatus)
        assertNull(unknownDomain.serialNumber)
        assertNull(unknownDomain.provisionedAt)
    }
}
