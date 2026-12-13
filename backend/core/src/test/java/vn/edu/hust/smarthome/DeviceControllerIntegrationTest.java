package vn.edu.hust.smarthome;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
class DeviceControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";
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
    void listAndGetDevices_EnforceHomeMembershipAndFilters() throws Exception {
        String ownerToken = loginAndGetAccessToken("owner", "password123");
        String memberToken = loginAndGetAccessToken("member", "password123");
        String outsiderToken = registerAndGetAccessToken("test_outsider");

        // Owner sees node-a & node-b
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .param("homeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items", hasSize(greaterThanOrEqualTo(2))))
                .andExpect(jsonPath("$.data.items[*].id", hasItems("node-a", "node-b")));

        // Filter by deviceType=ENVIRONMENT
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .param("deviceType", "ENVIRONMENT")
                        .param("keyword", "node-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value("node-a"));

        // Member can read node-a details
        mockMvc.perform(get(DEVICES_BASE + "/node-a")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("node-a"))
                .andExpect(jsonPath("$.data.tb_device_name").value("node-a"));

        // Outsider gets empty list when no homeId filter, and 403 on homeId=1 or /node-a
        mockMvc.perform(get(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        mockMvc.perform(get(DEVICES_BASE + "/node-a")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void createUpdatePatchDeleteDevice_EnforceRbacAndValidations() throws Exception {
        String ownerToken = loginAndGetAccessToken("owner", "password123");
        String memberToken = loginAndGetAccessToken("member", "password123");

        String testDeviceId = "node-c-test";
        createdDeviceIds.add(testDeviceId);

        String createBody = """
                {
                  "id": "%s",
                  "home_id": 1,
                  "room_id": 1,
                  "name": "ESP32 Node C - Test",
                  "tb_device_id": "cccccccc-0000-0000-0000-00000000000c",
                  "tb_device_name": "node-c-test",
                  "device_type": "ENVIRONMENT"
                }
                """.formatted(testDeviceId);

        // MEMBER cannot create device -> 403 Forbidden
        mockMvc.perform(post(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        // OWNER creates device -> 201 Created
        mockMvc.perform(post(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").value(testDeviceId))
                .andExpect(jsonPath("$.data.room_id").value(1))
                .andExpect(jsonPath("$.data.connection_status").value("OFFLINE"));

        // Duplicate tb_device_id -> 409 Conflict
        mockMvc.perform(post(DEVICES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": "node-d-dup",
                                  "home_id": 1,
                                  "name": "Dup Device",
                                  "tb_device_id": "cccccccc-0000-0000-0000-00000000000c",
                                  "tb_device_name": "node-d-dup",
                                  "device_type": "ENVIRONMENT"
                                }
                                """))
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
                                  "name": "ESP32 Node C - Updated",
                                  "tb_device_id": "cccccccc-0000-0000-0000-00000000000c",
                                  "tb_device_name": "node-c-test",
                                  "device_type": "SECURITY"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room_id").value(1))
                .andExpect(jsonPath("$.data.device_type").value("SECURITY"))
                .andExpect(jsonPath("$.data.name").value("ESP32 Node C - Updated"));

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
