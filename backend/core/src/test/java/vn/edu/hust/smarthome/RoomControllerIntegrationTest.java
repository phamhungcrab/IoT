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
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.RoomEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class RoomControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";
    private static final String HOMES_BASE = "/smarthome/api/v1/homes";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private HomeRepository homeRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private UserRepository userRepository;

    private MockMvc mockMvc;
    private final List<String> createdDeviceIds = new ArrayList<>();
    private final List<Long> createdHomeIds = new ArrayList<>();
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

        for (Long homeId : createdHomeIds) {
            homeRepository.findById(homeId).ifPresent(homeRepository::delete);
        }
        createdHomeIds.clear();

        for (String username : createdUsernames) {
            userRepository.findByUsername(username).ifPresent(userRepository::delete);
        }
        createdUsernames.clear();
    }

    @Test
    void roomCrudLifecycle_EnforcesRbacCrossHomeIsolationDuplicateCheckAndDeviceUnlinkOnDelete() throws Exception {
        String sysAdminToken = loginAndGetAccessToken("admin", "Admin@1234");
        String homeAdminToken = registerUserAndGetToken("test_room_admin");
        String homeMemberToken = registerUserAndGetToken("test_room_member");
        String outsiderToken = registerUserAndGetToken("test_room_outsider");

        Long homeAdminId = userRepository.findByUsername("test_room_admin").orElseThrow().getId();
        Long homeMemberId = userRepository.findByUsername("test_room_member").orElseThrow().getId();

        long homeAId = createHome(sysAdminToken, "Nhà Room A", homeAdminId, List.of(homeMemberId));
        long homeBId = createHome(sysAdminToken, "Nhà Room B", homeAdminId, List.of());

        // Home MEMBER cannot create room -> 403
        mockMvc.perform(post(HOMES_BASE + "/" + homeAId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeMemberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Phòng Cấm"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Home ADMIN creates room in Home A -> 201
        MvcResult createRoomARes = mockMvc.perform(post(HOMES_BASE + "/" + homeAId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "  Phòng Ngủ  ",
                                  "description": "Tầng 2"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.home_id").value(homeAId))
                .andExpect(jsonPath("$.data.name").value("Phòng Ngủ"))
                .andExpect(jsonPath("$.data.description").value("Tầng 2"))
                .andExpect(jsonPath("$.data.device_count").value(0))
                .andReturn();
        long roomA1Id = ((Number) JsonPath.read(createRoomARes.getResponse().getContentAsString(), "$.data.id")).longValue();

        // Duplicate name in same home (case-insensitive) -> 409 Conflict
        mockMvc.perform(post(HOMES_BASE + "/" + homeAId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "phòng ngủ"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        // Same room name in Home B is allowed -> 201
        MvcResult createRoomBRes = mockMvc.perform(post(HOMES_BASE + "/" + homeBId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Phòng Ngủ"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.home_id").value(homeBId))
                .andReturn();
        long roomB1Id = ((Number) JsonPath.read(createRoomBRes.getResponse().getContentAsString(), "$.data.id")).longValue();

        // HomeResponse.room_count reflects created rooms
        mockMvc.perform(get(HOMES_BASE + "/" + homeAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeMemberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room_count").value(1));

        // Cross-home isolation: reading Home B's room from Home A URL -> 404
        mockMvc.perform(get(HOMES_BASE + "/" + homeAId + "/rooms/" + roomB1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken))
                .andExpect(status().isNotFound());

        // Outsider cannot list rooms -> 403
        mockMvc.perform(get(HOMES_BASE + "/" + homeAId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Attach a device to roomA1Id and verify device_count = 1 in list & detail
        String deviceId = createTestDevice(homeAId, roomA1Id);

        mockMvc.perform(get(HOMES_BASE + "/" + homeAId + "/rooms")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeMemberToken)
                        .param("keyword", "ngủ"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(roomA1Id))
                .andExpect(jsonPath("$.data.items[0].device_count").value(1));

        mockMvc.perform(get(HOMES_BASE + "/" + homeAId + "/rooms/" + roomA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeMemberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.device_count").value(1));

        // PUT updates room fields
        mockMvc.perform(put(HOMES_BASE + "/" + homeAId + "/rooms/" + roomA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Phòng Master",
                                  "description": "Có ban công"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Phòng Master"))
                .andExpect(jsonPath("$.data.description").value("Có ban công"))
                .andExpect(jsonPath("$.data.device_count").value(1));

        // PATCH clears description while keeping name
        mockMvc.perform(patch(HOMES_BASE + "/" + homeAId + "/rooms/" + roomA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clear_description": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Phòng Master"))
                .andExpect(jsonPath("$.data.description").doesNotExist());

        // DELETE room unlinks device (room = null) without deleting the device
        mockMvc.perform(delete(HOMES_BASE + "/" + homeAId + "/rooms/" + roomA1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertTrue(roomRepository.findById(roomA1Id).isEmpty());
        DeviceEntity remainingDevice = deviceRepository.findById(deviceId).orElseThrow();
        assertNull(remainingDevice.getRoom());
        assertEquals(homeAId, remainingDevice.getHome().getId());

        // HomeResponse.room_count returns to 0
        mockMvc.perform(get(HOMES_BASE + "/" + homeAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room_count").value(0));
    }

    private long createHome(String sysAdminToken, String name, Long adminUserId, List<Long> memberIds) throws Exception {
        String membersJson = memberIds.toString();
        MvcResult res = mockMvc.perform(post(HOMES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sysAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "admin_user_id": %d,
                                  "member_user_ids": %s
                                }
                                """.formatted(name, adminUserId, membersJson)))
                .andExpect(status().isCreated())
                .andReturn();
        long homeId = ((Number) JsonPath.read(res.getResponse().getContentAsString(), "$.data.id")).longValue();
        createdHomeIds.add(homeId);
        return homeId;
    }

    private String createTestDevice(long homeId, long roomId) {
        HomeEntity home = homeRepository.findById(homeId).orElseThrow();
        RoomEntity room = roomRepository.findById(roomId).orElseThrow();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String deviceId = "room-test-dev-" + suffix;

        DeviceEntity saved = deviceRepository.saveAndFlush(DeviceEntity.builder()
                .id(deviceId)
                .home(home)
                .room(room)
                .name("Test Sensor " + suffix)
                .tbDeviceId("tb-id-" + suffix)
                .tbDeviceName("tb-name-" + suffix)
                .serialNumber("sn-" + suffix)
                .modelCode("ENV_NODE_V1")
                .certSerialNumber("CERT-" + suffix)
                .issuerCertSerial("CA-01")
                .certFingerprintSha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
                .certNotAfter(Instant.now().plus(365, ChronoUnit.DAYS))
                .deviceType(DeviceType.ENVIRONMENT)
                .connectionStatus(ConnectionStatus.ONLINE)
                .build());
        createdDeviceIds.add(saved.getId());
        return saved.getId();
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

    private String registerUserAndGetToken(String username) throws Exception {
        createdUsernames.add(username);
        MvcResult res = mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "Password@123",
                                  "full_name": "%s Full"
                                }
                                """.formatted(username, username, username)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(res.getResponse().getContentAsString(), "$.data.access_token");
    }
}
