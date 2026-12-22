package xyz.catuns.imp.api.proposal;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterAll;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.client.dto.UpdateClientRequest;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.entity.NameMatchMode;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.proposal.dto.ApproveProposalRequest;
import xyz.catuns.imp.api.proposal.dto.CheckProposalRequest;
import xyz.catuns.imp.api.proposal.dto.CreateProposalRequest;
import xyz.catuns.imp.api.proposal.dto.RejectProposalRequest;
import xyz.catuns.imp.api.questionbank.FakeQuestionBank;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Question proposals with the question bank on (a fake one): test plan F7 to F21.
 */
@SpringBootTest(properties = "ims.question-bank.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class QuestionProposalTest {

    static final FakeQuestionBank bank = new FakeQuestionBank();

    @DynamicPropertySource
    static void bankUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.question-bank.base-url", bank::url);
    }

    @AfterAll
    static void stopBank() {
        bank.stop();
    }

    private static final String PASSWORD = "Proposals123!";
    private static final Random RANDOM = new Random();

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired ClientRepository clientRepository;
    @Autowired InterviewProcessRepository processRepository;
    @Autowired InterviewSessionRepository sessionRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired CircuitBreaker questionBankCircuitBreaker;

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
        bank.reset();
        questionBankCircuitBreaker.reset();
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
    @DisplayName("F13: a check shows close bank questions and saves nothing")
    void checkShowsCloseQuestions() throws Exception {
        UUID existing = bankQuestion("Explain dependency injection in Spring.", "spring");
        bankQuestion("What is a Kubernetes pod?", "k8s");

        perform(supporterToken, post("/question-proposals/check"),
                new CheckProposalRequest(sessionId, "How does dependency injection work?", List.of()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matches.length()").value(1))
                .andExpect(jsonPath("$.matches[0].id").value(existing.toString()))
                .andExpect(jsonPath("$.matches[0].sameText").value(false))
                .andExpect(jsonPath("$.blocked").value(false));
        perform(supporterToken, post("/question-proposals/check"),
                new CheckProposalRequest(sessionId, "  explain dependency   injection in spring. ", null))
                .andExpect(jsonPath("$.matches[0].sameText").value(true));

        perform(adminToken, get("/sessions/" + sessionId + "/question-proposals"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(bank.questions).hasSize(2);
    }

    @Test
    @DisplayName("F7, F9, F11, F19: a BLOCK client's name in the text or a tag is refused; in the notes it is allowed")
    void blockedClientNames() throws Exception {
        perform(supporterToken, post("/question-proposals/check"),
                new CheckProposalRequest(sessionId, "At " + blockName.toUpperCase() + ", how do you deploy?", null))
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(jsonPath("$.clientNameHits[0].clientName").value(blockName))
                .andExpect(jsonPath("$.clientNameHits[0].field").value("BODY"));

        perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "At " + blockName + " we deploy daily. How?", null, null, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CLIENT_NAME_IN_QUESTION"))
                .andExpect(jsonPath("$.hits[0].mode").value("BLOCK"));
        perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "How do you deploy daily?", List.of(blockName.toLowerCase()), null, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.hits[0].field").value("TAG"));

        perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "How do you deploy daily?", List.of("ci"), "Asked at " + blockName, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.notes").value("Asked at " + blockName))
                .andExpect(jsonPath("$.clientName").value(blockName))
                .andExpect(jsonPath("$.round").value("Round 1"));
    }

    @Test
    @DisplayName("F12, F18: a WARN client's name is allowed and kept for the reviewer")
    void warnedClientNames() throws Exception {
        perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "Which " + warnName + " platform do you build for?", null, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientNameWarnings[0].clientId").value(warnClientId.toString()))
                .andExpect(jsonPath("$.clientNameWarnings[0].mode").value("WARN"))
                .andExpect(jsonPath("$.clientNameWarnings[0].field").value("BODY"))
                // No tags given: the session's technology.
                .andExpect(jsonPath("$.tags[0]").value("Java"));
    }

    @Test
    @DisplayName("F17: the same draft submitted twice is one pending proposal")
    void sameDraftOnce() throws Exception {
        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is a race condition?", null, null, null))
                .andExpect(status().isCreated())).get("id").asString();
        perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "  what is a   RACE condition? ", null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        perform(supporterToken, get("/sessions/" + sessionId + "/question-proposals"), null)
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("F14, F21: approval creates one bank question as the reviewer and links it to the session")
    void approve() throws Exception {
        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "Explain the Java memory model.", List.of("java", "Concurrency"),
                        "Follow up on volatile", 3))
                .andExpect(status().isCreated())).get("id").asString();
        assertThat(bank.questions).isEmpty();

        perform(reviewerToken, get("/question-proposals?status=PENDING&limit=100"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id == '" + id + "')].proposedBy.name").value("SUPPORTER"));

        JsonNode approved = json(perform(reviewerToken, post("/question-proposals/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy.id").value(reviewer.getId().toString())));
        UUID questionId = UUID.fromString(approved.get("createdQuestionId").asString());

        assertThat(bank.questions).hasSize(1);
        FakeQuestionBank.Question created = bank.questions.get(questionId);
        assertThat(created.body()).isEqualTo("Explain the Java memory model.");
        assertThat(created.tags()).containsExactly("java", "Concurrency");
        assertThat(created.createdBy()).isEqualTo(reviewer.getId());

        perform(supporterToken, get("/sessions/" + sessionId + "/questions"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionId").value(questionId.toString()))
                .andExpect(jsonPath("$[0].notes").value("Follow up on volatile"))
                .andExpect(jsonPath("$[0].displayOrder").value(3));

        perform(adminToken, post("/question-proposals/" + id + "/approve"), null)
                .andExpect(status().isConflict());
        assertThat(bank.questions).hasSize(1);
    }

    @Test
    @DisplayName("a reviewer's edits are checked again before approval")
    void approveWithEdits() throws Exception {
        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "How do you scale reads?", null, null, null))).get("id").asString();

        perform(reviewerToken, post("/question-proposals/" + id + "/approve"),
                new ApproveProposalRequest("How does " + blockName + " scale reads?", null))
                .andExpect(status().isUnprocessableContent());
        perform(reviewerToken, get("/question-proposals/" + id), null)
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.body").value("How do you scale reads?"));
        assertThat(bank.questions).isEmpty();

        perform(reviewerToken, post("/question-proposals/" + id + "/approve"),
                new ApproveProposalRequest("How do you scale database reads?", List.of("databases")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("How do you scale database reads?"))
                .andExpect(jsonPath("$.tags[0]").value("databases"));
        assertThat(bank.questions.values()).extracting(FakeQuestionBank.Question::body)
                .containsExactly("How do you scale database reads?");
    }

    @Test
    @DisplayName("F15: a rejection keeps the reason and creates nothing")
    void reject() throws Exception {
        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is your favourite colour?", null, null, null))).get("id").asString();

        perform(reviewerToken, post("/question-proposals/" + id + "/reject"), new RejectProposalRequest(" "))
                .andExpect(status().isBadRequest());
        perform(reviewerToken, post("/question-proposals/" + id + "/reject"), new RejectProposalRequest("Not technical"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Not technical"));
        perform(supporterToken, get("/question-proposals/" + id), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectionReason").value("Not technical"));

        perform(reviewerToken, post("/question-proposals/" + id + "/approve"), null)
                .andExpect(status().isConflict());
        assertThat(bank.questions).isEmpty();
        perform(supporterToken, get("/sessions/" + sessionId + "/questions"), null)
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("F20: who may propose, list and review")
    void access() throws Exception {
        String id = json(perform(supporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is a monad?", null, null, null))).get("id").asString();

        perform(supporterToken, post("/question-proposals/" + id + "/approve"), null).andExpect(status().isForbidden());
        perform(supporterToken, post("/question-proposals/" + id + "/reject"), new RejectProposalRequest("no"))
                .andExpect(status().isForbidden());
        perform(supporterToken, get("/question-proposals"), null).andExpect(status().isForbidden());
        perform(marketerToken, get("/question-proposals/" + id), null).andExpect(status().isForbidden());

        // A supporter not assigned to the session.
        perform(otherSupporterToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is a functor?", null, null, null)).andExpect(status().isForbidden());
        perform(otherSupporterToken, get("/sessions/" + sessionId + "/question-proposals"), null)
                .andExpect(status().isForbidden());
        // A reviewer reviews; proposing is for the session's people.
        perform(reviewerToken, post("/question-proposals"),
                new CreateProposalRequest(sessionId, "What is a functor?", null, null, null)).andExpect(status().isForbidden());

        assertThat(bank.questions).isEmpty();
    }

    @Test
    @DisplayName("only admins set a client's name match mode")
    void matchModeIsAdminOnly() throws Exception {
        perform(marketerToken, patch("/clients/" + warnClientId),
                new UpdateClientRequest(null, null, null, NameMatchMode.BLOCK))
                .andExpect(status().isForbidden());
        // Sending the current mode back is not a change.
        perform(marketerToken, patch("/clients/" + warnClientId),
                new UpdateClientRequest(null, "Retail", null, NameMatchMode.WARN))
                .andExpect(status().isOk());
        perform(adminToken, patch("/clients/" + warnClientId),
                new UpdateClientRequest(null, null, null, NameMatchMode.BLOCK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameMatchMode").value("BLOCK"));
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

    private UUID bankQuestion(String body, String... tags) {
        FakeQuestionBank.Question question = new FakeQuestionBank.Question(UUID.randomUUID(), 1, body,
                List.of(tags), true, Instant.now(), admin.getId());
        bank.questions.put(question.id(), question);
        return question.id();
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
