package xyz.catuns.imp.api.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.questionbank.FakeQuestionBankConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.user.dto.CreateUserRequest;
import xyz.catuns.imp.api.user.dto.UpdateUserRequest;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.util.Base64;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Users with several roles, and the REVIEWER role. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FakeQuestionBankConfiguration.class})
class UserRolesTest {

    private static final String PASSWORD = "UserRolesPass123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private String adminToken;

    @BeforeEach
    void setup() throws Exception {
        user("roles-admin@example.com", UserRole.ADMIN);
        adminToken = login("roles-admin@example.com");
    }

    @Test
    @DisplayName("an admin creates a supporter who also reviews; the token and login carry both roles")
    void supporterWhoReviews() throws Exception {
        String email = "reviewer-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateUserRequest(
                                "Rae Viewer", email, PASSWORD, Set.of(UserRole.REVIEWER, UserRole.SUPPORTER)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("SUPPORTER"))
                .andExpect(jsonPath("$.roles[1]").value("REVIEWER"));

        JsonNode login = loginResponse(email);
        assertThat(login.get("roles").toString()).isEqualTo("[\"supporter\",\"reviewer\"]");
        JsonNode claims = claims(login.get("accessToken").asString());
        assertThat(claims.get("authorities").toString()).isEqualTo("[\"ROLE_SUPPORTER\",\"ROLE_REVIEWER\"]");

        String token = login.get("accessToken").asString();
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.roles[1]").value("reviewer"));
        // Supporter pages still work: the role checks see every role the user holds.
        mockMvc.perform(get("/questions").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/users").param("role", "REVIEWER").param("size", "200")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.data[*].email").value(hasItem(email)));
        mockMvc.perform(get("/users").param("role", "SUPPORTER").param("size", "200")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.data[*].email").value(hasItem(email)));
    }

    @Test
    @DisplayName("a user with only REVIEWER can read questions and clients but not write them or manage users")
    void reviewerOnly() throws Exception {
        user("reviewer-only@example.com", UserRole.REVIEWER);
        String token = login("reviewer-only@example.com");

        mockMvc.perform(get("/questions").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        // Reviewers judge client-name hits in proposals, so they see client names.
        mockMvc.perform(get("/clients").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/clients").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nope Corp\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/questions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + UUID.randomUUID() + "\",\"topic\":\"t\",\"round\":\"r\",\"body\":\"b\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("an admin grants and removes REVIEWER; the change applies at the next login")
    void grantAndRemove() throws Exception {
        User supporter = user("grant-" + UUID.randomUUID() + "@example.com", UserRole.SUPPORTER);

        mockMvc.perform(patch("/users/" + supporter.getId()).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRequest(
                                null, null, Set.of(UserRole.SUPPORTER, UserRole.REVIEWER), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(hasItem("REVIEWER")));
        assertThat(loginResponse(supporter.getEmail()).get("roles").toString()).contains("reviewer");

        mockMvc.perform(patch("/users/" + supporter.getId()).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRequest(
                                "Renamed", null, null, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(hasItem("REVIEWER")));

        mockMvc.perform(patch("/users/" + supporter.getId()).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRequest(
                                null, null, Set.of(UserRole.SUPPORTER), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(not(hasItem("REVIEWER"))));
    }

    @Test
    @DisplayName("roles must be non-empty, and CANDIDATE is never combined")
    void invalidRoleSets() throws Exception {
        for (Set<UserRole> roles : java.util.List.<Set<UserRole>>of(Set.of(), Set.of(UserRole.CANDIDATE, UserRole.REVIEWER))) {
            mockMvc.perform(post("/users").header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new CreateUserRequest(
                                    "Bad Roles", "bad-" + UUID.randomUUID() + "@example.com", PASSWORD, roles))))
                    .andExpect(status().isBadRequest());
        }
        User supporter = user("keep-" + UUID.randomUUID() + "@example.com", UserRole.SUPPORTER);
        mockMvc.perform(patch("/users/" + supporter.getId()).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRequest(null, null, Set.of(), null))))
                .andExpect(status().isBadRequest());
        assertThat(userRepository.findById(supporter.getId()).orElseThrow().getRoles()).containsExactly(UserRole.SUPPORTER);
    }

    private JsonNode claims(String token) {
        return objectMapper.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
    }

    private User user(String email, UserRole role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setName(role.name());
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRoles(Set.of(role));
            return userRepository.save(user);
        });
    }

    private JsonNode loginResponse(String email) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception {
        return loginResponse(email).get("accessToken").asString();
    }
}
