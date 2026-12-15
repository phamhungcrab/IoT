package vn.edu.hust.smarthome;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RevokedCertificateRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Import(TestPkiFixtures.TestIntegrationConfig.class)
class X509DeviceProvisioningIntegrationTest {

    private static final String BASE = "/smarthome/api/v1";

    @Autowired
    private WebApplicationContext wac;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private RevokedCertificateRepository revokedCertificateRepository;

    @Autowired
    private HomeRepository homeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestPkiFixtures.RecordingThingsboardGateway tbGateway;

    private MockMvc mockMvc;
    private final List<String> createdDeviceIds = new ArrayList<>();
    private final List<String> createdRevocationSerials = new ArrayList<>();
    private final List<Long> createdHomeIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(wac)
                .apply(springSecurity())
                .build();
        tbGateway.reset();
    }

    @AfterEach
    void tearDown() {
        for (String id : createdDeviceIds) {
            deviceRepository.findById(id).ifPresent(deviceRepository::delete);
        }
        createdDeviceIds.clear();

        for (String certSerial : createdRevocationSerials) {
            revokedCertificateRepository.findById(certSerial).ifPresent(revokedCertificateRepository::delete);
        }
        createdRevocationSerials.clear();

        for (Long homeId : createdHomeIds) {
            homeRepository.findById(homeId).ifPresent(homeRepository::delete);
        }
        createdHomeIds.clear();
    }

    @Test
    void fullX509Onboarding_ReplayPrevention_RotateToken_UnbindAndRebindToAnotherHome() throws Exception {
        String ownerToken = loginAndGetToken("owner", "password123");
        String adminToken = loginAndGetToken("admin", "Admin@1234");
        String memberToken = loginAndGetToken("member", "password123");

        // Fresh environment must NOT pre-seed node-a or node-b
        assertTrue(deviceRepository.findBySerialNumber("node-a").isEmpty());
        assertTrue(deviceRepository.findBySerialNumber("node-b").isEmpty());

        var hierarchy = TestPkiFixtures.sharedHierarchy();
        var nodeABundle = hierarchy.issueDeviceG1("node-a", "ENV_NODE_V1");
        var nodeBBundle = hierarchy.issueDeviceG1("node-b", "SEC_NODE_V1");

        // Member cannot issue challenge -> 403
        mockMvc.perform(post(BASE + "/homes/1/devices/provision-challenge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial_number\":\"node-a\"}"))
                .andExpect(status().isForbidden());

        // 1. Challenge & Register node-a (using PEM chain)
        String nonceA = requestChallenge(ownerToken, 1L, "node-a");
        String sigA = nodeABundle.signNonceDerBase64(nonceA);

        MvcResult regA = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "ESP32 Node A - Phòng Khách",
                                  "room_id": 1,
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonceA, jsonString(nodeABundle.chainPem()), sigA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-a"))
                .andExpect(jsonPath("$.data.model_code").value("ENV_NODE_V1"))
                .andExpect(jsonPath("$.data.device_type").value("ENVIRONMENT"))
                .andExpect(jsonPath("$.data.mqtt_host").value("mqtt.smarthome.test"))
                .andExpect(jsonPath("$.data.mqtt_port").value(1883))
                .andExpect(jsonPath("$.data.access_token", not(blankString())))
                .andReturn();

        String deviceAId = JsonPath.read(regA.getResponse().getContentAsString(), "$.data.device_id");
        String tbDeviceAId = JsonPath.read(regA.getResponse().getContentAsString(), "$.data.tb_device_id");
        String initialTokenA = JsonPath.read(regA.getResponse().getContentAsString(), "$.data.access_token");
        createdDeviceIds.add(deviceAId);

        assertEquals("node-a", tbGateway.provisionedCommands.get(tbDeviceAId).serialNumber());
        assertEquals(initialTokenA, tbGateway.activeTokens.get(tbDeviceAId));

        // 2. Challenge & Register node-b (using Base64 DER + plain 64-byte signature)
        String nonceB = requestChallenge(ownerToken, 1L, "node-b");
        String sigB = nodeBBundle.signNoncePlain64Base64(nonceB);

        MvcResult regB = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "ESP32 Node B - Cửa Ra Vào",
                                  "room_id": 2,
                                  "nonce": "%s",
                                  "device_cert": "%s",
                                  "signature": "%s"
                                }
                                """.formatted(nonceB, nodeBBundle.deviceCertBase64Der(), sigB)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-b"))
                .andExpect(jsonPath("$.data.device_type").value("SECURITY"))
                .andReturn();
        createdDeviceIds.add(JsonPath.read(regB.getResponse().getContentAsString(), "$.data.device_id"));

        // 3. Replay Attack check on a fresh unregistered device
        var nodeCBundle = hierarchy.issueDeviceG1("node-c-replay", "ENV_NODE_V1");
        String nonceC = requestChallenge(ownerToken, 1L, "node-c-replay");
        String sigC = nodeCBundle.signNonceDerBase64(nonceC);

        // First attempt with WRONG signature consumes nonce immediately via GETDEL
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "Node C",
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonceC, jsonString(nodeCBundle.chainPem()), nodeABundle.signNonceDerBase64(nonceC))))
                .andExpect(status().isForbidden());

        // Replaying the same nonce even with valid signature MUST fail -> 400
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "Node C",
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonceC, jsonString(nodeCBundle.chainPem()), sigC)))
                .andExpect(status().isBadRequest());

        // 4. Token rotation changes ACCESS_TOKEN on ThingsBoard
        MvcResult rotRes = mockMvc.perform(post(BASE + "/devices/" + deviceAId + "/rotate-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.device_id").value(deviceAId))
                .andExpect(jsonPath("$.data.access_token", not(equalTo(initialTokenA))))
                .andReturn();
        String rotatedTokenA = JsonPath.read(rotRes.getResponse().getContentAsString(), "$.data.access_token");
        assertEquals(rotatedTokenA, tbGateway.activeTokens.get(tbDeviceAId));

        // 5. Unbind node-a from Home 1 -> deletes TB device & allows re-bind to Home 2
        mockMvc.perform(delete(BASE + "/devices/" + deviceAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk());
        assertTrue(tbGateway.deletedTbDeviceIds.contains(tbDeviceAId));
        assertTrue(deviceRepository.findById(deviceAId).isEmpty());

        Long home2Id = createSecondHome(adminToken, userRepository.findByUsername("owner").orElseThrow().getId());
        String nonceA2 = requestChallenge(ownerToken, home2Id, "node-a");
        MvcResult rebindRes = mockMvc.perform(post(BASE + "/homes/" + home2Id + "/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "ESP32 Node A - Nhà Mới",
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonceA2, jsonString(nodeABundle.chainPem()), nodeABundle.signNonceDerBase64(nonceA2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-a"))
                .andReturn();
        String reboundId = JsonPath.read(rebindRes.getResponse().getContentAsString(), "$.data.device_id");
        String reboundToken = JsonPath.read(rebindRes.getResponse().getContentAsString(), "$.data.access_token");
        createdDeviceIds.add(reboundId);
        assertNotEquals(rotatedTokenA, reboundToken);
    }

    @Test
    void intermediateCaRevocation_BlocksCompromisedBranchWhileAllowingNewIntermediateUnderSameRoot() throws Exception {
        String ownerToken = loginAndGetToken("owner", "password123");
        String adminToken = loginAndGetToken("admin", "Admin@1234");
        var hierarchy = TestPkiFixtures.sharedHierarchy();

        // Register a device under Intermediate G1
        var g1Active = hierarchy.issueDeviceG1("node-g1-active", "ENV_NODE_V1");
        String nonce1 = requestChallenge(ownerToken, 1L, "node-g1-active");
        MvcResult reg1 = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "Active G1 Device",
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonce1, jsonString(g1Active.chainPem()), g1Active.signNonceDerBase64(nonce1))))
                .andExpect(status().isCreated())
                .andReturn();
        String g1DeviceId = JsonPath.read(reg1.getResponse().getContentAsString(), "$.data.device_id");
        String g1TbId = JsonPath.read(reg1.getResponse().getContentAsString(), "$.data.tb_device_id");
        createdDeviceIds.add(g1DeviceId);

        // Resident ADMIN cannot revoke certificates -> 403
        String g1Serial = hierarchy.intermediateG1().serialHex();
        mockMvc.perform(post(BASE + "/pki/revocations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cert_serial_number": "%s",
                                  "cert_level": "INTERMEDIATE_CA",
                                  "reason": "Unauthorized attempt"
                                }
                                """.formatted(g1Serial)))
                .andExpect(status().isForbidden());

        // System ADMIN revokes Intermediate G1 AND unbinds active devices under G1
        createdRevocationSerials.add(g1Serial);
        mockMvc.perform(post(BASE + "/pki/revocations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cert_serial_number": "%s",
                                  "cert_level": "INTERMEDIATE_CA",
                                  "reason": "Factory station G1 key leak",
                                  "unbind_active_devices": true
                                }
                                """.formatted(g1Serial)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cert_level").value("INTERMEDIATE_CA"))
                .andExpect(jsonPath("$.data.unbound_device_count").value(greaterThanOrEqualTo(1)));

        assertTrue(deviceRepository.findById(g1DeviceId).isEmpty());
        assertTrue(tbGateway.deletedTbDeviceIds.contains(g1TbId));

        // Any other device signed by compromised G1 is now REJECTED -> 403
        var g1Other = hierarchy.issueDeviceG1("node-g1-new", "ENV_NODE_V1");
        String nonceBlocked = requestChallenge(ownerToken, 1L, "node-g1-new");
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "Blocked G1 Device",
                                  "nonce": "%s",
                                  "device_cert": %s,
                                  "signature": "%s"
                                }
                                """.formatted(nonceBlocked, jsonString(g1Other.chainPem()), g1Other.signNonceDerBase64(nonceBlocked))))
                .andExpect(status().isForbidden());

        // New device issued by fresh Intermediate G2 (same Root CA) SUCCEEDS -> 201!
        var g2Device = hierarchy.issueDeviceG2("node-g2-clean", "SEC_NODE_V1");
        String nonceG2 = requestChallenge(ownerToken, 1L, "node-g2-clean");
        MvcResult regG2 = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "Clean G2 Device",
                                  "nonce": "%s",
                                  "device_cert": "%s",
                                  "intermediate_cert": "%s",
                                  "signature": "%s"
                                }
                                """.formatted(
                                nonceG2,
                                g2Device.deviceCertBase64Der(),
                                g2Device.intermediateCertBase64Der(),
                                g2Device.signNonceDerBase64(nonceG2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-g2-clean"))
                .andReturn();
        createdDeviceIds.add(JsonPath.read(regG2.getResponse().getContentAsString(), "$.data.device_id"));
    }

    @Test
    void registerX509_SupportsFormUrlEncodedAndMultipartFormDataWithDerFilesAndText() throws Exception {
        String ownerToken = loginAndGetToken("owner", "password123");
        var hierarchy = TestPkiFixtures.sharedHierarchy();

        // 1. application/x-www-form-urlencoded via form parameters (.param)
        var formBundle1 = hierarchy.issueDeviceG2("node-form-1", "ENV_NODE_V1");
        String nonce1 = requestChallenge(ownerToken, 1L, "node-form-1");
        MvcResult formRes1 = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("device_name", "Form Node 1")
                        .param("room_id", "1")
                        .param("nonce", nonce1)
                        .param("device_cert", formBundle1.chainPem())
                        .param("signature", formBundle1.signNonceDerBase64(nonce1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-form-1"))
                .andExpect(jsonPath("$.data.device_type").value("ENVIRONMENT"))
                .andExpect(jsonPath("$.data.access_token", not(blankString())))
                .andReturn();
        createdDeviceIds.add(JsonPath.read(formRes1.getResponse().getContentAsString(), "$.data.device_id"));

        // 2. application/x-www-form-urlencoded via raw URL-encoded body stream
        var formBundle2 = hierarchy.issueDeviceG2("node-form-2", "SEC_NODE_V1");
        String nonce2 = requestChallenge(ownerToken, 1L, "node-form-2");
        String rawFormBody = "device_name=" + urlEncode("Form Node 2")
                + "&room_id=2"
                + "&nonce=" + urlEncode(nonce2)
                + "&device_cert=" + urlEncode(formBundle2.deviceCertBase64Der())
                + "&intermediate_cert=" + urlEncode(formBundle2.intermediateCertBase64Der())
                + "&signature=" + urlEncode(formBundle2.signNoncePlain64Base64(nonce2));

        MvcResult formRes2 = mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content(rawFormBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-form-2"))
                .andExpect(jsonPath("$.data.device_type").value("SECURITY"))
                .andExpect(jsonPath("$.data.access_token", not(blankString())))
                .andReturn();
        createdDeviceIds.add(JsonPath.read(formRes2.getResponse().getContentAsString(), "$.data.device_id"));

        // 3. multipart/form-data with binary .der certificate file uploads + text fields
        var mpBundle = hierarchy.issueDeviceG2("node-multipart-1", "ENV_NODE_V1");
        String nonce3 = requestChallenge(ownerToken, 1L, "node-multipart-1");
        MockMultipartFile deviceCertFile = new MockMultipartFile(
                "device_cert",
                "device.cert.der",
                "application/pkix-cert",
                mpBundle.certificate().getEncoded()
        );
        MockMultipartFile interCertFile = new MockMultipartFile(
                "intermediate_cert",
                "intermediate.cert.der",
                "application/pkix-cert",
                mpBundle.intermediateCertificate().getEncoded()
        );

        MvcResult mpRes = mockMvc.perform(multipart(BASE + "/homes/1/devices/register-x509")
                        .file(deviceCertFile)
                        .file(interCertFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .param("device_name", "Multipart DER Node")
                        .param("room_id", "1")
                        .param("nonce", nonce3)
                        .param("signature", mpBundle.signNonceDerBase64(nonce3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.serial_number").value("node-multipart-1"))
                .andExpect(jsonPath("$.data.device_type").value("ENVIRONMENT"))
                .andExpect(jsonPath("$.data.access_token", not(blankString())))
                .andReturn();
        createdDeviceIds.add(JsonPath.read(mpRes.getResponse().getContentAsString(), "$.data.device_id"));

        // 4. Validation errors on multipart/form-data and x-www-form-urlencoded preserve snake_case fields
        mockMvc.perform(multipart(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.error", containsString("device_name")))
                .andExpect(jsonPath("$.error", containsString("device_cert")));

        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("room_id", "not-a-number")
                        .param("device_name", "Invalid Room"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // 5. Unsupported Content-Type -> 415 Unsupported Media Type
        mockMvc.perform(post(BASE + "/homes/1/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value(415));

        // 6. OpenAPI spec exposes all 3 content-types for /register-x509
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/smarthome/api/v1/homes/{homeId}/devices/register-x509'].post.requestBody.content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/smarthome/api/v1/homes/{homeId}/devices/register-x509'].post.requestBody.content['multipart/form-data']").exists())
                .andExpect(jsonPath("$.paths['/smarthome/api/v1/homes/{homeId}/devices/register-x509'].post.requestBody.content['application/x-www-form-urlencoded']").exists());
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String requestChallenge(String token, Long homeId, String serialNumber) throws Exception {
        MvcResult res = mockMvc.perform(post(BASE + "/homes/" + homeId + "/devices/provision-challenge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial_number\":\"" + serialNumber + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.data.nonce");
    }

    private Long createSecondHome(String adminToken, Long ownerUserId) throws Exception {
        MvcResult res = mockMvc.perform(post(BASE + "/homes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Second Test Home",
                                  "address": "HUST Lab",
                                  "admin_user_id": %d
                                }
                                """.formatted(ownerUserId)))
                .andExpect(status().isCreated())
                .andReturn();
        Number idNum = JsonPath.read(res.getResponse().getContentAsString(), "$.data.id");
        Long id = idNum.longValue();
        createdHomeIds.add(id);
        return id;
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post(BASE + "/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.data.access_token");
    }

    private static String jsonString(String value) {
        return "\"" + value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "\\n") + "\"";
    }
}
