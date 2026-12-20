package vn.edu.hust.smarthome

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.edu.hust.smarthome.core.ble.BleProvisioningProtocol
import vn.edu.hust.smarthome.domain.model.BleProvisionConfigPayload
import vn.edu.hust.smarthome.domain.model.BleProvisionErrorCode
import vn.edu.hust.smarthome.domain.model.BleProvisionException

class BleProvisioningProtocolTest {

    @Test
    fun uuidsAndAdvertisingPrefix_matchFirmwareProtocol() {
        assertEquals("e7b50001-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.SERVICE_UUID_STR)
        assertEquals("e7b50002-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_DEVICE_INFO_UUID_STR)
        assertEquals("e7b50003-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_CHALLENGE_NONCE_UUID_STR)
        assertEquals("e7b50004-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_DEVICE_CERT_UUID_STR)
        assertEquals("e7b50005-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_INTERMEDIATE_CERT_UUID_STR)
        assertEquals("e7b50006-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_NONCE_SIGNATURE_UUID_STR)
        assertEquals("e7b50007-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_PROVISION_CONFIG_UUID_STR)
        assertEquals("e7b50008-8c3a-4f1b-9a2d-504d48390000", BleProvisioningProtocol.CHAR_PROVISION_STATUS_UUID_STR)

        assertEquals("node-a", BleProvisioningProtocol.serialHintFromAdvertisedName("SmartHome-node-a"))
        assertNull(BleProvisioningProtocol.serialHintFromAdvertisedName("OtherDevice"))
    }

    @Test
    fun parseDeviceInfoJson_extractsChunkMetadata() {
        val raw = """{"v":1,"sn":"node-b","mc":"SEC_NODE_V1","dev_len":940,"inter_len":910,"chunk":400,"dev_chunks":3,"inter_chunks":3}"""
            .toByteArray(StandardCharsets.UTF_8)
        val info = BleProvisioningProtocol.parseDeviceInfoJson(raw)
        assertEquals("node-b", info.serialNumber)
        assertEquals("SEC_NODE_V1", info.modelCode)
        assertEquals(3, info.devChunks)
        assertEquals(3, info.interChunks)
        assertEquals(400, info.chunkSize)
        assertEquals("2", BleProvisioningProtocol.encodeChunkIndex(2).toString(StandardCharsets.US_ASCII))
    }

    @Test
    fun buildConfigAndSplitChunks_reassemblesExactJsonWithinLimit() {
        val payload = BleProvisionConfigPayload(
            deviceName = "Cảm biến Phòng Khách",
            wifiSsid = "HUST-Lab-2.4G",
            wifiPassword = "super-secret-password",
            mqttHost = "thingsboard.example.vn",
            mqttPort = 8883,
            accessToken = "tok-abc-123"
        )
        val bytes = BleProvisioningProtocol.buildProvisionConfigJson(payload)
        assertTrue(bytes.size <= BleProvisioningProtocol.MAX_CONFIG_JSON_BYTES)

        val chunksMtu100 = BleProvisioningProtocol.splitConfigChunks(bytes, negotiatedMtu = 100)
        assertTrue(chunksMtu100.all { it.size <= 97 })
        val reassembled = chunksMtu100.fold(ByteArray(0)) { acc, part -> acc + part }
        assertEquals(bytes.toString(StandardCharsets.UTF_8), reassembled.toString(StandardCharsets.UTF_8))

        val chunksDefault = BleProvisioningProtocol.splitConfigChunks(bytes, negotiatedMtu = 512)
        assertTrue(chunksDefault.all { it.size <= 180 })
    }

    @Test
    fun buildConfig_rejectsOversizeJson() {
        val huge = BleProvisionConfigPayload(
            deviceName = "A".repeat(250),
            wifiSsid = "B".repeat(200),
            wifiPassword = "C".repeat(150),
            mqttHost = "host",
            mqttPort = 1883,
            accessToken = "tok"
        )
        try {
            BleProvisioningProtocol.buildProvisionConfigJson(huge)
            throw AssertionError("Expected BleProvisionException")
        } catch (e: BleProvisionException) {
            assertEquals(BleProvisionErrorCode.PROTOCOL_ERROR, e.code)
        }
    }
}
