package xyz.catuns.imp.api.proposal;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.entity.NameMatchMode;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.proposal.dto.CheckProposalRequest;
import xyz.catuns.imp.api.proposal.dto.CreateProposalRequest;
import xyz.catuns.imp.api.question.entity.Question;
import xyz.catuns.imp.api.question.repository.QuestionRepository;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Question proposals with the question bank off: approval creates the question in IMS's own table.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class QuestionProposalLocalTest {

    private static final String PASSWORD = "Proposals123!";
    private static final Random RANDOM = new Random();

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired ClientRepository clientRepository;
    @Autowired InterviewProcessRepository processRepository;
    @Autowired InterviewSessionRepository sessionRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired QuestionRepository questionRepository;

    private User admin;
    private User reviewer;
    private String adminToken;
    private String supporterToken;
    private String otherSupporterToken;
    private String reviewerToken;
    private String marketerToken;
    /** Client names made of random letters, so other tests' clients never match them. */
    private String blockName;
    private String warnName;
    private UUID warnClientId;
    private UUID sessionId;

    @BeforeEach
    void setup() throws Exception {
        admin = user("qp-admin@example.com", UserRole.ADMIN);
        User supporter = user("qp-supporter@example.com", UserRole.SUPPORTER);
        user("qp-other-supporter@example.com", UserRole.SUPPORTER);
        reviewer = user("qp-reviewer@example.com", UserRole.REVIEWER);
        User marketer = user("qp-marketer@example.com", UserRole.MARKETER);
        User candidate = user("qp-candidate@example.com", UserRole.CANDIDATE);
        adminToken = login(admin.getEmail());
        supporterToken = login(supporter.getEmail());
        otherSupporterToken = login("qp-other-supporter@example.com");
        reviewerToken = login(reviewer.getEmail());
        marketerToken = login(marketer.getEmail());

        blockName = "Zq" + letters(8);
        UUID blockClientId = client(blockName, NameMatchMode.BLOCK);
        warnName = "Wq" + letters(8);
        warnClientId = client(warnName, NameMatchMode.WARN);

        InterviewProcess process = new InterviewProcess();
        process.setCandidateId(candidate.getId());
        process.setClientId(blockClientId);
        process.setMarketerId(marketer.getId());
        process.setTechnology("Java");
        UUID processId = processRepository.save(process).getId();
        InterviewSession session = new InterviewSession();
        session.setProcessId(processId);
        session.setSupporterId(supporter.getId());
        session.setRound("Round 1");
        session.setMode("Video");
        session.setDurationMinutes(60);
        session.setScheduledAt(Instant.now().plus(7, ChronoUnit.DAYS));
        sessionId = sessionRepository.save(session).getId();
    }

    @Test
    @DisplayName("matches come from IMS's questions; approval creates one there with the session's client and round")
    void approveCreatesALocalQuestion() throws Exception {
        Question existing = new Question();
        existing.setClientId(warnClientId);
        existing.setTopic("jvm");
        existing.setRound("Round 2");
        existing.setBody("Explain garbage collection " + letters(6) + ".");
        existing.setCreatedBy(admin.getId());
        existing = questionRepository.save(existing);

        perform(supporterToken, post("/question-proposals/check"),
                new CheckProposalRequest(sessionId, existing.getBody(), null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matches[0].id").value(existing.getId().toString()))
                .andExpect(jsonPath("$.matches[0].sameText").value(true));

        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is escape analysis " + letters(6) + "?", List.of("jvm", "performance"), null, null))
                .andExpect(status().isCreated())).get("id").asString();
        UUID questionId = UUID.fromString(json(perform(reviewerToken, post("/question-proposals/" + id + "/approve"), null)
                .andExpect(status().isOk())).get("createdQuestionId").asString());

        Question created = questionRepository.findById(questionId).orElseThrow();
        assertThat(created.getTopic()).isEqualTo("jvm, performance");
        assertThat(created.getRound()).isEqualTo("Round 1");
        assertThat(created.getCreatedBy()).isEqualTo(reviewer.getId());
        perform(supporterToken, get("/sessions/" + sessionId + "/questions"), null)
                .andExpect(jsonPath("$[0].questionId").value(questionId.toString()));
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(request);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private UUID client(String name, NameMatchMode mode) {
        Client client = new Client();
        client.setName(name);
        client.setNameMatchMode(mode);
        return clientRepository.save(client).getId();
    }

    private static String letters(int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) {
            s.append((char) ('a' + RANDOM.nextInt(26)));
        }
        return s.toString();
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

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asString();
    }
}
