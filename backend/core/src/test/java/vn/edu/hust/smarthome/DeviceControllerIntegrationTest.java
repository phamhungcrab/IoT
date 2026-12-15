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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Import(TestPkiFixtures.TestIntegrationConfig.class)
class DeviceControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";
    private static final String HOMES_BASE = "/smarthome/api/v1/homes";
    private static final String DEVICES_BASE = "/smarthome/api/v1/devices";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private UserRepository userRepository;

    private MockMvc mockMvc;
    private final List<String> createdDeviceIds = new ArrayList<>();
    private final List<String> createdUsernames = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @AfterEach
    void tearDown() {
        for (String deviceId : createdDeviceIds) {
            deviceRepository.findById(deviceId).ifPresent(deviceRepository::delete);
        }
        createdDeviceIds.clear();

        for (String username : createdUsernames) {
            userRepository.findByUsername(username).ifPresent(userRepository::delete);
        }
        createdUsernames.clear();
    }

    @Test
    void listAndGetDevices_EnforceHomeMembershipAndFiltersAfterX509Provisioning() throws Exception {
        String ownerToken = loginAndGetAccessToken("owner", "password123");
        String memberToken = loginAndGetAccessToken("member", "password123");
        String outsiderToken = registerAndGetAccessToken("test_outsider");

        String nodeAId = provisionViaX509(ownerToken, 1L, 1L, "node-a-ctrl", "ENV_NODE_V1", "ESP32 Node A");
        String nodeBId = provisionViaX509(ownerToken, 1L, 2L, "node-b-ctrl", "SEC_NODE_V1", "ESP32 Node B");

        // Owner sees newly provisioned node-a-ctrl & node-b-ctrl
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .param("homeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items", hasSize(greaterThanOrEqualTo(2))))
                .andExpect(jsonPath("$.data.items[*].id", hasItems(nodeAId, nodeBId)));

        // Filter by deviceType=ENVIRONMENT + keyword=node-a-ctrl
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .param("deviceType", "ENVIRONMENT")
                        .param("keyword", "node-a-ctrl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(nodeAId))
                .andExpect(jsonPath("$.data.items[0].serial_number").value("node-a-ctrl"));

        // Member can read device details
        mockMvc.perform(get(DEVICES_BASE + "/" + nodeAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(nodeAId))
                .andExpect(jsonPath("$.data.tb_device_name").value("node-a-ctrl"));

        // Outsider gets empty list when no homeId filter, and 403 on homeId=1 or /{id}
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        mockMvc.perform(get(DEVICES_BASE + "/" + nodeAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void x509Create_UpdatePatchRotateAndDeleteDevice_EnforceRbacAndValidations() throws Exception {
        String ownerToken = loginAndGetAccessToken("owner", "password123");
        String memberToken = loginAndGetAccessToken("member", "password123");

        String serial = "node-c-test";
        var bundle = TestPkiFixtures.sharedHierarchy().issueDeviceG1(serial, "ENV_NODE_V1");

        // MEMBER cannot create challenge -> 403 Forbidden
        mockMvc.perform(post(HOMES_BASE + "/1/devices/provision-challenge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial_number\":\"" + serial + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        // OWNER provisions device via X.509 -> 201 Created
        String testDeviceId = provisionBundle(ownerToken, 1L, 1L, bundle, "ESP32 Node C - Test");

        // Duplicate challenge for already-bound serial -> 409 Conflict
        mockMvc.perform(post(HOMES_BASE + "/1/devices/provision-challenge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial_number\":\"" + serial + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        // MEMBER cannot PATCH -> 403
        mockMvc.perform(patch(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Rename\"}"))
                .andExpect(status().isForbidden());

        // OWNER PATCHes name and room_id -> 200
        mockMvc.perform(patch(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "room_id": 2,
                                  "name": "ESP32 Node C - Patched"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room_id").value(2))
                .andExpect(jsonPath("$.data.name").value("ESP32 Node C - Patched"));

        // OWNER PUTs full update -> 200
        mockMvc.perform(put(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "room_id": 1,
                                  "name": "ESP32 Node C - Updated"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room_id").value(1))
                .andExpect(jsonPath("$.data.name").value("ESP32 Node C - Updated"));

        // MEMBER cannot rotate token -> 403; OWNER rotates -> 200
        mockMvc.perform(post(DEVICES_BASE + "/" + testDeviceId + "/rotate-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(DEVICES_BASE + "/" + testDeviceId + "/rotate-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.access_token", not(blankString())));

        // MEMBER cannot DELETE -> 403
        mockMvc.perform(delete(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // OWNER DELETEs -> 200, subsequent GET -> 404
        mockMvc.perform(delete(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get(DEVICES_BASE + "/" + testDeviceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    private String provisionViaX509(
            String ownerToken,
            Long homeId,
            Long roomId,
            String serialNumber,
            String modelCode,
            String deviceName
    ) throws Exception {
        var bundle = TestPkiFixtures.sharedHierarchy().issueDeviceG1(serialNumber, modelCode);
        return provisionBundle(ownerToken, homeId, roomId, bundle, deviceName);
    }

    private String provisionBundle(
            String ownerToken,
            Long homeId,
            Long roomId,
            TestPkiFixtures.DeviceBundle bundle,
            String deviceName
    ) throws Exception {
        MvcResult chal = mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/devices/provision-challenge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serial_number\":\"" + bundle.serialNumber() + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String nonce = JsonPath.read(chal.getResponse().getContentAsString(), "$.data.nonce");
        String sig = bundle.signNonceDerBase64(nonce);

        MvcResult reg = mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/devices/register-x509")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "device_name": "%s",
                                  "room_id": %d,
                                  "nonce": "%s",
                                  "device_cert": "%s",
                                  "signature": "%s"
                                }
                                """.formatted(deviceName, roomId, nonce, bundle.deviceCertBase64Der(), sig)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(reg.getResponse().getContentAsString(), "$.data.device_id");
        createdDeviceIds.add(id);
        return id;
    }

    private String loginAndGetAccessToken(String usernameOrEmail, String password) throws Exception {
        MvcResult res = mockMvc.perform(post(AUTH_BASE + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(usernameOrEmail, password)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.data.access_token");
    }

    private String registerAndGetAccessToken(String username) throws Exception {
        createdUsernames.add(username);
        MvcResult res = mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "Password@123",
                                  "full_name": "Outsider User"
                                }
                                """.formatted(username, username)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.data.access_token");
    }
}
