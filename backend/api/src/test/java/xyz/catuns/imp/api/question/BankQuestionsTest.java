package xyz.catuns.imp.api.question;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.apikey.dto.CreateApiKeyRequest;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.question.dto.CreateQuestionRequest;
import xyz.catuns.imp.api.question.dto.CreateSessionQuestionItem;
import xyz.catuns.imp.api.question.dto.CreateSessionQuestionRequest;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.dto.UpdateQuestionRequest;
import xyz.catuns.imp.api.question.repository.QuestionRepository;
import xyz.catuns.imp.api.questionbank.FakeQuestionBank;
import xyz.catuns.imp.api.questionbank.QuestionCacheInvalidator;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The question endpoints with {@code ims.question-bank.enabled}: questions live in the bank (a
 * fake one here), links, client and round stay in IMS.
 */
@SpringBootTest(properties = "ims.question-bank.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class BankQuestionsTest {

    static final FakeQuestionBank bank = new FakeQuestionBank();

    @DynamicPropertySource
    static void bankUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.question-bank.base-url", bank::url);
    }

    @AfterAll
    static void stopBank() {
        bank.stop();
    }

    private static final String PASSWORD = "BankQuestions123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired ClientRepository clientRepository;
    @Autowired InterviewProcessRepository processRepository;
    @Autowired InterviewSessionRepository sessionRepository;
    @Autowired QuestionRepository questionRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired CircuitBreaker questionBankCircuitBreaker;
    @Autowired KafkaConnectionDetails kafka;

    private User admin;
    private User supporter;
    private String adminToken;
    private String supporterToken;
    private UUID clientId;
    private String clientName;
    private UUID sessionId;

    @BeforeEach
    void setup() throws Exception {
        bank.reset();
        questionBankCircuitBreaker.reset();
        admin = user("bq-admin@example.com", UserRole.ADMIN);
        supporter = user("bq-supporter@example.com", UserRole.SUPPORTER);
        User marketer = user("bq-marketer@example.com", UserRole.MARKETER);
        User candidate = user("bq-candidate@example.com", UserRole.CANDIDATE);
        adminToken = login(admin.getEmail());
        supporterToken = login(supporter.getEmail());

        clientName = "BankQ Corp " + UUID.randomUUID();
        Client client = new Client();
        client.setName(clientName);
        client.setIndustry("Finance");
        clientId = clientRepository.save(client).getId();
        InterviewProcess process = new InterviewProcess();
        process.setCandidateId(candidate.getId());
        process.setClientId(clientId);
        process.setMarketerId(marketer.getId());
        process.setTechnology("Java " + UUID.randomUUID());
        UUID processId = processRepository.save(process).getId();
        sessionId = session(processId, "Round 1");
    }

    @Test
    @DisplayName("create, read, edit and retire go to the bank; topic is its tags")
    void questionLifecycleInTheBank() throws Exception {
        JsonNode created = json(mockMvc.perform(as(adminToken, post("/questions"),
                        new CreateQuestionRequest(clientId, "spring, ioc", "Technical", "Explain the IoC container.")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.topic").value("spring, ioc"))
                .andExpect(jsonPath("$.version").value(1))
                .andReturn().getResponse().getContentAsString());
        UUID id = UUID.fromString(created.get("id").asString());

        FakeQuestionBank.Question stored = bank.questions.get(id);
        assertThat(stored.tags()).containsExactly("spring", "ioc");
        assertThat(stored.createdBy()).isEqualTo(admin.getId());
        assertThat(questionRepository.existsById(id)).isFalse();

        mockMvc.perform(as(adminToken, patch("/questions/" + id),
                        new UpdateQuestionRequest("spring", "Final", "Explain the IoC container and DI.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.topic").value("spring"));

        mockMvc.perform(get("/questions/" + id).header("Authorization", "Bearer " + supporterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("Explain the IoC container and DI."));

        mockMvc.perform(delete("/questions/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertThat(bank.questions.get(id).active()).isFalse();

        mockMvc.perform(as(adminToken, post("/sessions/" + sessionId + "/questions"), new LinkQuestionRequest(id, 1, null)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("session links hold bank IDs; client and round come from the session")
    void sessionQuestionsComeFromTheBank() throws Exception {
        UUID id = bankQuestion("Explain the Java memory model.", "java", "concurrency");
        bankQuestion("Not asked for this client.", "java");

        mockMvc.perform(as(supporterToken, post("/sessions/" + sessionId + "/questions"), new LinkQuestionRequest(id, 1, "notes")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("Explain the Java memory model."));

        mockMvc.perform(get("/sessions/" + sessionId + "/questions").header("Authorization", "Bearer " + supporterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionId").value(id.toString()))
                .andExpect(jsonPath("$[0].topic").value("java, concurrency"))
                .andExpect(jsonPath("$[0].notes").value("notes"));

        mockMvc.perform(get("/questions").param("clientId", clientId.toString())
                        .header("Authorization", "Bearer " + supporterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(id.toString()))
                .andExpect(jsonPath("$.data[0].round").value("Round 1"))
                .andExpect(jsonPath("$.data[0].clientId").value(clientId.toString()));

        mockMvc.perform(get("/questions").param("clientId", clientId.toString()).param("q", "memory")
                        .header("Authorization", "Bearer " + supporterToken))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/questions").param("clientId", clientId.toString()).param("topic", "python")
                        .header("Authorization", "Bearer " + supporterToken))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/questions").param("topic", "java")
                        .header("Authorization", "Bearer " + supporterToken))
                .andExpect(jsonPath("$.data.length()").value(2));

        String export = mockMvc.perform(get("/questions/export").param("clientId", clientId.toString())
                        .header("Authorization", "Bearer " + supporterToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(export).contains("## " + clientName, "### java, concurrency",
                "- **[Round 1]** Explain the Java memory model.");
    }

    @Test
    @DisplayName("an admin's bulk add creates bank questions; a supporter's is refused by the bank")
    void bulkAddRespectsTheBanksRoles() throws Exception {
        CreateSessionQuestionRequest request = new CreateSessionQuestionRequest(List.of(
                new CreateSessionQuestionItem(clientId, "sql", "Round 1", "What is an index?", 1, null)));

        JsonNode refused = json(mockMvc.perform(as(supporterToken, post("/sessions/" + sessionId + "/questions/bulk"), request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        assertThat(refused.get("failed").asInt()).isEqualTo(1);
        assertThat(bank.questions).isEmpty();

        JsonNode added = json(mockMvc.perform(as(adminToken, post("/sessions/" + sessionId + "/questions/bulk"), request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        assertThat(added.get("created").asInt()).isEqualTo(1);
        UUID id = UUID.fromString(added.get("results").get(0).get("questionId").asString());
        assertThat(bank.questions.get(id).tags()).containsExactly("sql");
        assertThat(questionRepository.existsById(id)).isFalse();
    }

    @Test
    @DisplayName("an AI agent's API key reads through a token IMS signs for the bank")
    void aiAgentReadsWithAMintedToken() throws Exception {
        UUID id = bankQuestion("Explain garbage collection.", "jvm");
        mockMvc.perform(as(adminToken, post("/sessions/" + sessionId + "/questions"), new LinkQuestionRequest(id, 1, null)))
                .andExpect(status().isCreated());
        String rawKey = json(mockMvc.perform(as(supporterToken, post("/api-keys"), new CreateApiKeyRequest("bq", 1)))
                .andReturn().getResponse().getContentAsString()).get("key").asString();
        bank.calls.clear();

        mockMvc.perform(get("/questions/" + id).header("X-API-Key", rawKey))
                .andExpect(status().isOk());

        FakeQuestionBank.Call call = bank.calls.getFirst();
        JsonNode audience = call.claims().get("aud");
        assertThat(audience.isArray() ? audience.get(0).asString() : audience.asString()).isEqualTo("question-bank");
        assertThat(call.claims().get("uid").asString()).isEqualTo(supporter.getId().toString());
        assertThat(call.claims().get("authorities").get(0).asString()).isEqualTo("ROLE_AI_AGENT");
    }

    @Test
    @DisplayName("with the bank down, an uncached read answers 503, not an empty list")
    void bankDownIsServiceUnavailable() throws Exception {
        UUID id = bankQuestion("Explain CAP.", "distributed");
        mockMvc.perform(as(adminToken, post("/sessions/" + sessionId + "/questions"), new LinkQuestionRequest(id, 1, null)))
                .andExpect(status().isCreated());
        bank.down = true;

        mockMvc.perform(get("/sessions/" + sessionId + "/questions").header("Authorization", "Bearer " + supporterToken))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("QUESTION_BANK_UNAVAILABLE"));
    }

    @Test
    @DisplayName("a bank event clears the cached lists of the sessions that use the question")
    void bankEventsClearCachedSessionLists() throws Exception {
        UUID id = bankQuestion("Explain CQRS.", "architecture");
        UUID untouched = bankQuestion("Explain event sourcing.", "architecture");
        UUID otherSession = session(sessionRepository.findById(sessionId).orElseThrow().getProcessId(), "Round 2");
        for (UUID[] link : new UUID[][]{{sessionId, id}, {otherSession, untouched}}) {
            mockMvc.perform(as(adminToken, post("/sessions/" + link[0] + "/questions"), new LinkQuestionRequest(link[1], 1, null)))
                    .andExpect(status().isCreated());
        }
        assertThat(sessionBody(sessionId)).isEqualTo("Explain CQRS.");
        assertThat(sessionBody(otherSession)).isEqualTo("Explain event sourcing.");

        // Edited in the bank by another system: IMS serves its cached text until the event arrives.
        bankEdit(id, "Explain CQRS and when not to use it.");
        bankEdit(untouched, "Explain event sourcing, edited.");
        assertThat(sessionBody(sessionId)).isEqualTo("Explain CQRS.");

        Map<String, Object> config = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, String.join(",", kafka.getBootstrapServers()),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        try (KafkaProducer<String, byte[]> producer = new KafkaProducer<>(config)) {
            // The value is the bank's Avro; IMS reads only the key.
            producer.send(new ProducerRecord<>(QuestionCacheInvalidator.VERSION_CREATED, id.toString(), new byte[]{0, 0, 0, 0, 1})).get();
            producer.send(new ProducerRecord<>(QuestionCacheInvalidator.RETIRED, "not-a-uuid", new byte[0])).get();
        }

        long deadline = System.currentTimeMillis() + 30_000;
        while (!sessionBody(sessionId).equals("Explain CQRS and when not to use it.")) {
            assertThat(System.currentTimeMillis()).as("cache cleared within 30 s").isLessThan(deadline);
            Thread.sleep(250);
        }
        assertThat(sessionBody(otherSession)).isEqualTo("Explain event sourcing.");
    }

    private String sessionBody(UUID session) throws Exception {
        return json(mockMvc.perform(get("/sessions/" + session + "/questions").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get(0).get("body").asString();
    }

    private void bankEdit(UUID id, String body) {
        FakeQuestionBank.Question q = bank.questions.get(id);
        bank.questions.put(id, new FakeQuestionBank.Question(id, q.version() + 1, body, q.tags(), true,
                q.createdAt(), q.createdBy()));
    }

    private UUID bankQuestion(String body, String... tags) {
        FakeQuestionBank.Question question = new FakeQuestionBank.Question(UUID.randomUUID(), 1, body,
                List.of(tags), true, Instant.now(), admin.getId());
        bank.questions.put(question.id(), question);
        return question.id();
    }

    private UUID session(UUID processId, String round) {
        InterviewSession session = new InterviewSession();
        session.setProcessId(processId);
        session.setSupporterId(supporter.getId());
        session.setRound(round);
        session.setMode("Video");
        session.setDurationMinutes(60);
        session.setScheduledAt(Instant.now().plus(7, ChronoUnit.DAYS));
        return sessionRepository.save(session).getId();
    }

    private MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request, Object body) {
        return request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body);
    }

    private User user(String email, UserRole role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setName(role.name());
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRoles(java.util.Set.of(role));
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
