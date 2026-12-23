package xyz.catuns.imp.api.question;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.config.CacheConfig;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.questionbank.FakeQuestionBank;
import xyz.catuns.imp.api.questionbank.FakeQuestionBankConfiguration;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test plan F1 to F6: session links, client and round from the session, and the prep view
 * ({@code GET /sessions/:id/prep}), with the question bank faked.
 * <p>
 * Client X has candidate A's session {@code a2} ("2nd round") and {@code a1} ("Round 1"), and
 * candidate B's session {@code b2} ("2nd  Round"). Client Y has candidate B's session {@code y2}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FakeQuestionBankConfiguration.class})
class SessionPrepTest {

    private static final String PASSWORD = "SessionPrep123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired FakeQuestionBank bank;
    @Autowired CircuitBreaker questionBankCircuitBreaker;
    @Autowired CacheManager cacheManager;
    @Autowired UserRepository userRepository;
    @Autowired ClientRepository clientRepository;
    @Autowired InterviewProcessRepository processRepository;
    @Autowired InterviewSessionRepository sessionRepository;
    @Autowired SessionQuestionRepository sessionQuestionRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private String adminToken;
    private String otherSupporterToken;
    private String candidateAToken;
    private String candidateBToken;
    private UUID a2;
    private UUID a1;
    private UUID b2;
    private UUID y2;

    @BeforeEach
    void setup() throws Exception {
        bank.reset();
        questionBankCircuitBreaker.reset();
        Objects.requireNonNull(cacheManager.getCache(CacheConfig.QUESTIONS_BY_SESSION)).clear();

        User admin = user("sp-admin@example.com", UserRole.ADMIN);
        User supporter = user("sp-supporter@example.com", UserRole.SUPPORTER);
        user("sp-other-supporter@example.com", UserRole.SUPPORTER);
        User marketer = user("sp-marketer@example.com", UserRole.MARKETER);
        User candidateA = user("sp-candidate-a@example.com", UserRole.CANDIDATE);
        User candidateB = user("sp-candidate-b@example.com", UserRole.CANDIDATE);
        adminToken = login(admin.getEmail());
        otherSupporterToken = login("sp-other-supporter@example.com");
        candidateAToken = login(candidateA.getEmail());
        candidateBToken = login(candidateB.getEmail());

        UUID clientX = client("Prep X " + UUID.randomUUID());
        UUID clientY = client("Prep Y " + UUID.randomUUID());
        UUID processA = process(candidateA, clientX, marketer);
        UUID processB = process(candidateB, clientX, marketer);
        UUID processY = process(candidateB, clientY, marketer);
        a2 = session(processA, supporter, "2nd round", 1);
        a1 = session(processA, supporter, "Round 1", 2);
        b2 = session(processB, supporter, "2nd  Round", 3);
        y2 = session(processY, supporter, "2nd round", 4);
    }

    @Test
    @DisplayName("F1: the same question in sessions for two clients is two rows and one bank question")
    void sameQuestionForTwoClients() throws Exception {
        UUID q = bankQuestion("Explain the Java memory model.", "java");
        link(a2, q, 1, null);
        link(y2, q, 1, null);

        assertThat(sessionQuestionRepository.findSessionIdsByQuestionId(q)).containsExactlyInAnyOrder(a2, y2);
        assertThat(bank.questions).hasSize(1);
        prep(adminToken, a2).andExpect(jsonPath("$.questions[0].questionId").value(q.toString()))
                .andExpect(jsonPath("$.sessions").value(2));
        prep(adminToken, y2).andExpect(jsonPath("$.questions[0].questionId").value(q.toString()))
                .andExpect(jsonPath("$.sessions").value(1));
    }

    @Test
    @DisplayName("F2: the same question in two sessions for one client is two rows")
    void sameQuestionTwiceForOneClient() throws Exception {
        UUID q = bankQuestion("What is a race condition?", "concurrency");
        link(a2, q, 1, null);
        link(b2, q, 1, null);

        assertThat(sessionQuestionRepository.findSessionIdsByQuestionId(q)).containsExactlyInAnyOrder(a2, b2);
        prep(adminToken, a2)
                .andExpect(jsonPath("$.questions.length()").value(1))
                .andExpect(jsonPath("$.questions[0].timesAsked").value(2));
    }

    @Test
    @DisplayName("F3: the same question linked twice in one session is refused")
    void sameQuestionTwiceInOneSession() throws Exception {
        UUID q = bankQuestion("What is a deadlock?", "concurrency");
        link(a2, q, 1, null).andExpect(status().isCreated());
        link(a2, q, 2, null).andExpect(status().isConflict());

        assertThat(sessionQuestionRepository.findSessionIdsByQuestionId(q)).containsExactly(a2);
    }

    @Test
    @DisplayName("F4: \"2nd round\" and \"2nd  Round\" are one round: prep for either shows both sessions' questions, each once")
    void roundsMatchIgnoringCaseAndSpacing() throws Exception {
        UUID shared = bankQuestion("Explain bean scopes.", "spring");
        UUID fromA = bankQuestion("What is IoC?", "spring");
        UUID fromB = bankQuestion("What is AOP?", "spring");
        UUID otherRound = bankQuestion("Tell me about yourself.", "behavioral");
        UUID otherClient = bankQuestion("What is a pod?", "k8s");
        link(a2, shared, 1, null);
        link(a2, fromA, 2, null);
        link(b2, shared, 1, null);
        link(b2, fromB, 3, null);
        link(a1, otherRound, 1, null);
        link(y2, otherClient, 1, null);

        for (UUID session : List.of(a2, b2)) {
            prep(adminToken, session)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sessions").value(2))
                    .andExpect(jsonPath("$.questions.length()").value(3))
                    .andExpect(jsonPath("$.questions[0].questionId").value(shared.toString()))
                    .andExpect(jsonPath("$.questions[0].timesAsked").value(2))
                    .andExpect(jsonPath("$.questions[1].questionId").value(fromA.toString()))
                    .andExpect(jsonPath("$.questions[2].questionId").value(fromB.toString()));
        }
        prep(adminToken, a1).andExpect(jsonPath("$.questions.length()").value(1))
                .andExpect(jsonPath("$.questions[0].questionId").value(otherRound.toString()));
    }

    @Test
    @DisplayName("F5: prep is in display order; supporters see the notes, candidates never do")
    void notesForSupportersOnly() throws Exception {
        UUID second = bankQuestion("Explain volatile.", "java");
        UUID first = bankQuestion("Explain the happens-before relation.", "java");
        link(a2, second, 2, "Ask about double-checked locking");
        link(a2, first, 1, "The client cares about latency");
        link(b2, second, 4, "Follow up on memory barriers");

        // Any supporter, not only the session's.
        prep(otherSupporterToken, a2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].questionId").value(first.toString()))
                .andExpect(jsonPath("$.questions[0].displayOrder").value(1))
                .andExpect(jsonPath("$.questions[1].questionId").value(second.toString()))
                .andExpect(jsonPath("$.questions[1].notes.length()").value(2))
                .andExpect(jsonPath("$.questions[1].notes[0]").value("Ask about double-checked locking"));
        perform(otherSupporterToken, get("/sessions/" + a2 + "/questions"))
                .andExpect(jsonPath("$[0].notes").value("The client cares about latency"));

        prep(candidateAToken, a2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andExpect(jsonPath("$.questions[0].notes").value(nullValue()))
                .andExpect(jsonPath("$.questions[1].notes").value(nullValue()));
        perform(candidateAToken, get("/sessions/" + a2 + "/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].body").value("Explain the happens-before relation."))
                .andExpect(jsonPath("$[0].notes").value(nullValue()))
                .andExpect(jsonPath("$[1].notes").value(nullValue()));
        // Candidate B's prep shows what was asked in A's session too, without A's supporter's notes.
        prep(candidateBToken, b2)
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andExpect(jsonPath("$.questions[1].notes").value(nullValue()));

        // A candidate reads only their own sessions.
        prep(candidateAToken, b2).andExpect(status().isForbidden());
        perform(candidateAToken, get("/sessions/" + b2 + "/questions")).andExpect(status().isForbidden());
        perform(candidateBToken, get("/sessions/" + a2 + "/questions")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("F6: with the bank down, prep serves cached text if present, otherwise 503, never an empty list")
    void bankDown() throws Exception {
        UUID cached = bankQuestion("Explain CAP.", "distributed");
        UUID uncached = bankQuestion("Explain Raft.", "distributed");
        link(a2, cached, 1, null);
        link(b2, cached, 1, null);
        link(a1, uncached, 1, null);
        prep(adminToken, a2).andExpect(status().isOk());

        bank.down = true;
        prep(adminToken, a2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].body").value("Explain CAP."));
        prep(adminToken, a1)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("QUESTION_BANK_UNAVAILABLE"));
        perform(candidateAToken, get("/sessions/" + a1 + "/questions"))
                .andExpect(status().isServiceUnavailable());
    }

    private ResultActions prep(String token, UUID sessionId) throws Exception {
        return perform(token, get("/sessions/" + sessionId + "/prep"));
    }

    private ResultActions link(UUID sessionId, UUID questionId, int order, String notes) throws Exception {
        return mockMvc.perform(post("/sessions/" + sessionId + "/questions")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LinkQuestionRequest(questionId, order, notes))));
    }

    private ResultActions perform(String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private UUID bankQuestion(String body, String... tags) {
        FakeQuestionBank.Question question = new FakeQuestionBank.Question(UUID.randomUUID(), 1, body,
                List.of(tags), true, Instant.now(), null);
        bank.questions.put(question.id(), question);
        return question.id();
    }

    private UUID client(String name) {
        Client client = new Client();
        client.setName(name);
        return clientRepository.save(client).getId();
    }

    private UUID process(User candidate, UUID clientId, User marketer) {
        InterviewProcess process = new InterviewProcess();
        process.setCandidateId(candidate.getId());
        process.setClientId(clientId);
        process.setMarketerId(marketer.getId());
        process.setTechnology("Java");
        return processRepository.save(process).getId();
    }

    private UUID session(UUID processId, User supporter, String round, int daysAgo) {
        InterviewSession session = new InterviewSession();
        session.setProcessId(processId);
        session.setSupporterId(supporter.getId());
        session.setRound(round);
        session.setMode("Video");
        session.setDurationMinutes(60);
        session.setScheduledAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        return sessionRepository.save(session).getId();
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
