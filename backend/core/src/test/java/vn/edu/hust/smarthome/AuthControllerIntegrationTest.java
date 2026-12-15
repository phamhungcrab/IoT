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
class AuthControllerIntegrationTest {

    private static final String AUTH_BASE = "/smarthome/api/v1/auth";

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
    void registerAndDuplicateConflict_BehaveCorrectly() throws Exception {
        String username = "test_reg_user";
        createdUsernames.add(username);

        String payload = """
                {
                  "username": "%s",
                  "email": "%s@smarthome.local",
                  "password": "Password@123",
                  "full_name": "Test Registered User"
                }
                """.formatted(username, username);

        mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.token_type").value("Bearer"))
                .andExpect(jsonPath("$.data.access_token").isNotEmpty())
                .andExpect(jsonPath("$.data.refresh_token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value(username))
                .andExpect(jsonPath("$.data.user.system_role").value("ROLE_USER"));

        // Duplicate username -> 409 Conflict
        mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void loginMeAndBadCredentials_BehaveCorrectly() throws Exception {
        // Unauthenticated /me -> 401
        mockMvc.perform(get(AUTH_BASE + "/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(401));

        // Bad password -> 401
        mockMvc.perform(post(AUTH_BASE + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "owner",
                                  "password": "wrong-password"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(401));

        // Login with email -> 200 + home membership
        MvcResult loginRes = mockMvc.perform(post(AUTH_BASE + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "owner@smarthome.local",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.user.username").value("owner"))
                .andExpect(jsonPath("$.data.user.homes[0].home_id").value(1))
                .andExpect(jsonPath("$.data.user.homes[0].home_role").value("ADMIN"))
                .andReturn();

        String accessToken = JsonPath.read(loginRes.getResponse().getContentAsString(), "$.data.access_token");

        mockMvc.perform(get(AUTH_BASE + "/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("owner"))
                .andExpect(jsonPath("$.data.homes", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    void refreshRotationAndReuseDetection_RevokesFamily() throws Exception {
        String username = "test_refresh_user";
        createdUsernames.add(username);

        MvcResult regRes = mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "Password@123",
                                  "full_name": "Refresh Test User"
                                }
                                """.formatted(username, username)))
                .andExpect(status().isCreated())
                .andReturn();

        String oldRefresh = JsonPath.read(regRes.getResponse().getContentAsString(), "$.data.refresh_token");

        // First refresh -> 200 and new token pair
        MvcResult refreshRes = mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refresh_token").value(not(oldRefresh)))
                .andReturn();

        String newRefresh = JsonPath.read(refreshRes.getResponse().getContentAsString(), "$.data.refresh_token");

        // Replaying oldRefresh -> 401 and revokes entire family (including newRefresh)
        mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        // Now newRefresh must also be revoked -> 401
        mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + newRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void changePasswordAndLogout_RevokeOldSessions() throws Exception {
        String username = "test_pwd_user";
        createdUsernames.add(username);

        MvcResult regRes = mockMvc.perform(post(AUTH_BASE + "/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "email": "%s@smarthome.local",
                                  "password": "OldPassword@123",
                                  "full_name": "Password Test User"
                                }
                                """.formatted(username, username)))
                .andExpect(status().isCreated())
                .andReturn();

        String accessToken = JsonPath.read(regRes.getResponse().getContentAsString(), "$.data.access_token");
        String refreshToken = JsonPath.read(regRes.getResponse().getContentAsString(), "$.data.refresh_token");

        // Wrong current password -> 400
        mockMvc.perform(put(AUTH_BASE + "/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "current_password": "NotThePassword",
                                  "new_password": "NewPassword@123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // Change password -> 200
        mockMvc.perform(put(AUTH_BASE + "/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "current_password": "OldPassword@123",
                                  "new_password": "NewPassword@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Old refresh token invalidated after password change
        mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());

        // Login with new password -> 200, then logout -> 200
        MvcResult newLogin = mockMvc.perform(post(AUTH_BASE + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username_or_email": "%s",
                                  "password": "NewPassword@123"
                                }
                                """.formatted(username)))
                .andExpect(status().isOk())
                .andReturn();

        String newAccess = JsonPath.read(newLogin.getResponse().getContentAsString(), "$.data.access_token");
        String newRefresh = JsonPath.read(newLogin.getResponse().getContentAsString(), "$.data.refresh_token");

        mockMvc.perform(post(AUTH_BASE + "/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + newRefresh + "\",\"logout_all\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post(AUTH_BASE + "/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refresh_token\":\"" + newRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }
}
