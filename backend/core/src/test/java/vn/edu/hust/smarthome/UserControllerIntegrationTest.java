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
import vn.edu.hust.smarthome.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class UserControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";
    private static final String USERS_BASE = "/smarthome/api/v1/users";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    private MockMvc mockMvc;
    private final List<String> createdUsernames = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @AfterEach
    void tearDown() {
        for (String username : createdUsernames) {
            userRepository.findByUsername(username).ifPresent(userRepository::delete);
        }
        createdUsernames.clear();
    }

    @Test
    void adminCrudListLookupAndGuards_BehaveCorrectly() throws Exception {
        String adminToken = loginAndGetAccessToken("admin", "Admin@1234");
        String residentToken = loginAndGetAccessToken("member", "password123");

        // ROLE_USER cannot list or create users -> 403
        mockMvc.perform(get(USERS_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + residentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        String testUsername = "test_managed_user";
        createdUsernames.add(testUsername);

        mockMvc.perform(post(USERS_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "Password@123",
                                  "full_name": "Blocked User"
                                }
                                """.formatted(testUsername, testUsername)))
                .andExpect(status().isForbidden());

        // ROLE_ADMIN creates user -> 201
        MvcResult createRes = mockMvc.perform(post(USERS_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "Password@123",
                                  "full_name": "Managed User"
                                }
                                """.formatted(testUsername, testUsername)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.username").value(testUsername))
                .andExpect(jsonPath("$.data.system_role").value("ROLE_USER"))
                .andExpect(jsonPath("$.data.is_active").value(true))
                .andReturn();

        Number createdIdNum = JsonPath.read(createRes.getResponse().getContentAsString(), "$.data.id");
        long createdUserId = createdIdNum.longValue();

        // Filter and search users as ROLE_ADMIN
        mockMvc.perform(get(USERS_BASE)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("systemRole", "ROLE_USER")
                        .param("isActive", "true")
                        .param("keyword", testUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(createdUserId));

        // Get user detail
        mockMvc.perform(get(USERS_BASE + "/" + createdUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(testUsername));

        // Lookup active ROLE_USER by username or email
        mockMvc.perform(get(USERS_BASE + "/lookup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + residentToken)
                        .param("identifier", testUsername))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(createdUserId))
                .andExpect(jsonPath("$.data.full_name").value("Managed User"));

        // Lookup does not expose ROLE_ADMIN accounts
        mockMvc.perform(get(USERS_BASE + "/lookup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + residentToken)
                        .param("identifier", "admin"))
                .andExpect(status().isNotFound());

        // Created user logs in to obtain refresh token
        MvcResult loginUserRes = mockMvc.perform(post(AUTH_BASE + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "%s",
                                  "password": "Password@123"
                                }
                                """.formatted(testUsername)))
                .andExpect(status().isOk())
                .andReturn();
        String userAccess = JsonPath.read(loginUserRes.getResponse().getContentAsString(), "$.data.access_token");
        String userRefresh = JsonPath.read(loginUserRes.getResponse().getContentAsString(), "$.data.refresh_token");

        // User updates own profile (/users/me)
        mockMvc.perform(patch(USERS_BASE + "/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "full_name": "Self Updated Name",
                                  "email": "self_updated_%s@smarthome.local"
                                }
                                """.formatted(testUsername)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.full_name").value("Self Updated Name"))
                .andExpect(jsonPath("$.data.email").value("self_updated_" + testUsername + "@smarthome.local"));

        // Admin cannot disable self or delete self
        Long adminId = userRepository.findByUsername("admin").orElseThrow().getId();
        mockMvc.perform(patch(USERS_BASE + "/" + adminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"is_active\":false}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete(USERS_BASE + "/" + adminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Cannot promote a home member to ROLE_ADMIN
        Long memberId = userRepository.findByUsername("member").orElseThrow().getId();
        mockMvc.perform(patch(USERS_BASE + "/" + memberId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"system_role\":\"ROLE_ADMIN\"}"))
                .andExpect(status().isBadRequest());

        // Cannot delete sole ADMIN of a home ("owner" user)
        Long soleHomeAdminId = userRepository.findByUsername("owner").orElseThrow().getId();
        mockMvc.perform(delete(USERS_BASE + "/" + soleHomeAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Admin disables created user -> revokes refresh token & blocks login
        mockMvc.perform(patch(USERS_BASE + "/" + createdUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"is_active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_active").value(false));

        mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + userRefresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // Admin deletes created user -> 200, then GET -> 404
        mockMvc.perform(delete(USERS_BASE + "/" + createdUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get(USERS_BASE + "/" + createdUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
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
}
