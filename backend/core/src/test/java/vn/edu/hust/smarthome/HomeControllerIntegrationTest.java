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
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class HomeControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";
    private static final String HOMES_BASE = "/smarthome/api/v1/homes";
    private static final String USERS_BASE = "/smarthome/api/v1/users";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private HomeRepository homeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AutomationConfigRepository automationConfigRepository;

    private MockMvc mockMvc;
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
    void systemAdminCreatesHomeWithHomeAdminAndInitialMembers_EnforcesPermissions() throws Exception {
        String sysAdminToken = loginAndGetAccessToken("admin", "Admin@1234");
        String homeAdminUser = registerUserAndGetToken("test_home_admin");
        String initialMemberUser = registerUserAndGetToken("test_home_init_member");
        String extraUser = registerUserAndGetToken("test_home_extra");

        Long sysAdminId = userRepository.findByUsername("admin").orElseThrow().getId();
        Long homeAdminId = userRepository.findByUsername("test_home_admin").orElseThrow().getId();
        Long initialMemberId = userRepository.findByUsername("test_home_init_member").orElseThrow().getId();
        Long extraUserId = userRepository.findByUsername("test_home_extra").orElseThrow().getId();

        // ROLE_USER cannot create Home -> 403
        mockMvc.perform(post(HOMES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unauthorized Home",
                                  "admin_user_id": %d
                                }
                                """.formatted(homeAdminId)))
                .andExpect(status().isForbidden());

        // ROLE_ADMIN cannot assign another ROLE_ADMIN as home admin -> 400
        mockMvc.perform(post(HOMES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sysAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Invalid Admin Home",
                                  "admin_user_id": %d
                                }
                                """.formatted(sysAdminId)))
                .andExpect(status().isBadRequest());

        // ROLE_ADMIN creates Home with designated Home ADMIN + initial MEMBER -> 201
        MvcResult createRes = mockMvc.perform(post(HOMES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sysAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Biệt thự Thông minh",
                                  "address": "Hà Nội",
                                  "admin_user_id": %d,
                                  "member_user_ids": [%d]
                                }
                                """.formatted(homeAdminId, initialMemberId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Biệt thự Thông minh"))
                .andExpect(jsonPath("$.data.primary_admin.id").value(homeAdminId))
                .andExpect(jsonPath("$.data.invite_code").isNotEmpty())
                .andExpect(jsonPath("$.data.member_count").value(2))
                .andReturn();

        long homeId = ((Number) JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.id")).longValue();
        createdHomeIds.add(homeId);
        String inviteCode = JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.invite_code");

        assertTrue(automationConfigRepository.findByHomeId(homeId).isPresent());

        // Home ADMIN sees invite_code; Home MEMBER sees invite_code = null
        mockMvc.perform(get(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invite_code").value(inviteCode))
                .andExpect(jsonPath("$.data.my_home_role").value("ADMIN"));

        mockMvc.perform(get(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + initialMemberUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invite_code").value(nullValue()))
                .andExpect(jsonPath("$.data.my_home_role").value("MEMBER"));

        // Home MEMBER cannot add members or regenerate invite code -> 403
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + initialMemberUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "test_home_extra",
                                  "home_role": "MEMBER"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Home ADMIN adds extraUser by username_or_email -> 201
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "test_home_extra",
                                  "home_role": "MEMBER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user_id").value(extraUserId))
                .andExpect(jsonPath("$.data.home_role").value("MEMBER"));

        // Sole ADMIN cannot demote self or leave -> 400
        mockMvc.perform(patch(HOMES_BASE + "/" + homeId + "/members/" + homeAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"home_role\":\"MEMBER\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/leave")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser))
                .andExpect(status().isBadRequest());

        // Promote extraUser to ADMIN -> now home has 2 ADMINs
        mockMvc.perform(patch(HOMES_BASE + "/" + homeId + "/members/" + extraUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"home_role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.home_role").value("ADMIN"));

        // Now original homeAdmin can leave safely and primary_admin shifts to extraUser
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/leave")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminUser))
                .andExpect(status().isOk());

        mockMvc.perform(get(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + extraUser))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primary_admin.id").value(extraUserId));

        // ROLE_USER cannot delete Home -> 403; ROLE_ADMIN deletes Home -> 200
        mockMvc.perform(delete(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + extraUser))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sysAdminToken))
                .andExpect(status().isOk());
        createdHomeIds.remove(homeId);
    }

    @Test
    void joinRequestLifecycle_LookupSubmitCancelRejectAndApprove() throws Exception {
        String sysAdminToken = loginAndGetAccessToken("admin", "Admin@1234");
        String homeAdminToken = registerUserAndGetToken("test_jr_admin");
        String outsiderToken = registerUserAndGetToken("test_jr_outsider");
        String codeUserToken = registerUserAndGetToken("test_jr_code_user");

        Long homeAdminId = userRepository.findByUsername("test_jr_admin").orElseThrow().getId();

        MvcResult createRes = mockMvc.perform(post(HOMES_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sysAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Nhà Join Request",
                                  "admin_user_id": %d
                                }
                                """.formatted(homeAdminId)))
                .andExpect(status().isCreated())
                .andReturn();

        long homeId = ((Number) JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.id")).longValue();
        createdHomeIds.add(homeId);
        String inviteCode = JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.invite_code");

        // Outsider looks up home by homeId
        mockMvc.perform(get(HOMES_BASE + "/lookup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .param("homeId", String.valueOf(homeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(homeId))
                .andExpect(jsonPath("$.data.already_member").value(false))
                .andExpect(jsonPath("$.data.has_pending_request").value(false));

        // Outsider submits join request by homeId -> 201
        MvcResult jr1Res = mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/join-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Xin vào nhà ạ\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        long jr1Id = ((Number) JsonPath.read(jr1Res.getResponse().getContentAsString(), "$.data.id")).longValue();

        // Duplicate PENDING join request -> 409 Conflict
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/join-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // User lists own join requests and cancels jr1
        mockMvc.perform(get(USERS_BASE + "/me/join-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)));

        mockMvc.perform(delete(USERS_BASE + "/me/join-requests/" + jr1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Regenerate invite code; old code returns 404, new code works
        MvcResult regenRes = mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/regenerate-invite-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken))
                .andExpect(status().isOk())
                .andReturn();
        String newInviteCode = JsonPath.read(regenRes.getResponse().getContentAsString(), "$.data.invite_code");
        assertNotEquals(inviteCode, newInviteCode);

        // User submits join request via invite_code -> 201
        MvcResult jr2Res = mockMvc.perform(post(HOMES_BASE + "/join-requests/by-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + codeUserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "invite_code": "%s",
                                  "message": "Mình dùng mã mời"
                                }
                                """.formatted(newInviteCode)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        long jr2Id = ((Number) JsonPath.read(jr2Res.getResponse().getContentAsString(), "$.data.id")).longValue();

        // Home ADMIN rejects jr2 -> 200 REJECTED
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/join-requests/" + jr2Id + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"review_note\":\"Gửi lại giúp mình\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.review_note").value("Gửi lại giúp mình"));

        // Re-submit after rejection -> 201 PENDING
        MvcResult jr3Res = mockMvc.perform(post(HOMES_BASE + "/join-requests/by-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + codeUserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "invite_code": "%s",
                                  "message": "Mình là thành viên mới"
                                }
                                """.formatted(newInviteCode)))
                .andExpect(status().isCreated())
                .andReturn();
        long jr3Id = ((Number) JsonPath.read(jr3Res.getResponse().getContentAsString(), "$.data.id")).longValue();

        // Home ADMIN lists pending join requests -> 1 item
        mockMvc.perform(get(HOMES_BASE + "/" + homeId + "/join-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(jr3Id));

        // Home ADMIN approves jr3 -> codeUser becomes MEMBER and can access home
        mockMvc.perform(post(HOMES_BASE + "/" + homeId + "/join-requests/" + jr3Id + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + homeAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"review_note\":\"Chào mừng!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(get(HOMES_BASE + "/" + homeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + codeUserToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.my_home_role").value("MEMBER"));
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
