package vn.edu.hust.smarthome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.hust.smarthome.core.qr.DeviceQrParser

class DeviceQrParserTest {

    @Test
    fun parse_validStructuredPkiCliQrJson_succeeds() {
        val raw = """{"v":1,"sn":"node-a","mc":"ENV_NODE_V1","cert_sn":"0a1b2c3d"}"""
        val res = DeviceQrParser.parse(raw)
        assertTrue(res.isSuccess)
        val payload = res.getOrThrow()
        assertEquals(1, payload.version)
        assertEquals("node-a", payload.serialNumber)
        assertEquals("ENV_NODE_V1", payload.modelCode)
        assertEquals("0a1b2c3d", payload.certSerialHex)
        assertTrue(payload.isStructuredJson)
    }

    @Test
    fun parse_ignoresUnknownFutureFields() {
        val raw = """{"v":1,"sn":"ESP32-SEC-01","mc":"SEC_NODE_V1","extra_field":"hello"}"""
        val payload = DeviceQrParser.parse(raw).getOrThrow()
        assertEquals("ESP32-SEC-01", payload.serialNumber)
        assertEquals("SEC_NODE_V1", payload.modelCode)
        assertNull(payload.certSerialHex)
    }

    @Test
    fun parse_rejectsUnsupportedVersionOrMissingSerialOrInvalidChars() {
        assertTrue(DeviceQrParser.parse("""{"v":2,"sn":"node-a"}""").isFailure)
        assertTrue(DeviceQrParser.parse("""{"v":1,"mc":"ENV_NODE_V1"}""").isFailure)
        assertTrue(DeviceQrParser.parse("""{"v":1,"sn":"  "}""").isFailure)
        assertTrue(DeviceQrParser.parse("""{"v":1,"sn":"bad serial;drop"}""").isFailure)
        assertTrue(DeviceQrParser.parse("""{not valid json""").isFailure)
        assertTrue(DeviceQrParser.parse("https://evil.example.com/qr").isFailure)
        assertTrue(DeviceQrParser.parse("").isFailure)
    }

    @Test
    fun parse_supportsRawSerialFallbackOnlyWhenAllowed() {
        val ok = DeviceQrParser.parse("ESP32-ENV-001", allowRawSerialFallback = true).getOrThrow()
        assertEquals("ESP32-ENV-001", ok.serialNumber)
        assertFalse(ok.isStructuredJson)

        assertTrue(DeviceQrParser.parse("ESP32-ENV-001", allowRawSerialFallback = false).isFailure)
    }
}
