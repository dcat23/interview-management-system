package xyz.catuns.imp.api.edupulse;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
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
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.auth.dto.LoginRequest;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.question.entity.SessionQuestion;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.entity.SessionStatus;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /edupulse/prep}, who may call it, and linking a candidate's EduPulse account. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class EduPulsePrepTest {

    private static final String ISSUER = "https://tenant.example.auth0.com/";
    private static final String AUDIENCE = "https://api.edupulse.test";
    private static final String PASSWORD = "EduPulsePrep123!";
    private static final RSAKey KEY = key();
    private static final HttpServer JWKS = jwks();

    @DynamicPropertySource
    static void auth0(DynamicPropertyRegistry registry) {
        registry.add("ims.edupulse.issuer", () -> ISSUER);
        registry.add("ims.edupulse.audience", () -> AUDIENCE);
        registry.add("ims.edupulse.jwk-set-uri", () -> "http://localhost:" + JWKS.getAddress().getPort() + "/jwks.json");
    }

    @AfterAll
    static void stopJwks() {
        JWKS.stop(0);
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository users;
    @Autowired ClientRepository clients;
    @Autowired InterviewProcessRepository processes;
    @Autowired InterviewSessionRepository sessions;
    @Autowired SessionQuestionRepository sessionQuestions;
    @Autowired PasswordEncoder passwordEncoder;

    private User marketer;
    private User supporter;
    private User ada;
    private User ben;
    private String adaAccount;

    @BeforeEach
    void people() {
        marketer = user(UserRole.MARKETER);
        supporter = user(UserRole.SUPPORTER);
        ada = user(UserRole.CANDIDATE);
        ben = user(UserRole.CANDIDATE);
        adaAccount = account();
    }

    @Test
    @DisplayName("upcoming interviews' prep, soonest first, each question once, and nothing but IDs")
    void prepIsIdsInOrder() throws Exception {
        UUID clientX = client();
        UUID clientY = client();
        UUID adaX = process(ada, clientX);
        UUID adaY = process(ada, clientY);
        UUID later = session(adaX, "2nd round", 5, SessionStatus.SCHEDULED);
        UUID sooner = session(adaY, "Round 1", 2, SessionStatus.RESCHEDULED);
        UUID bensSameRound = session(process(ben, clientX), "2nd  Round", -9, SessionStatus.PASSED);
        UUID bensOtherRound = session(process(ben, clientX), "Final", -8, SessionStatus.PASSED);
        UUID done = session(adaX, "Round 1", -3, SessionStatus.PASSED);
        UUID cancelled = session(adaY, "Final", 9, SessionStatus.CANCELLED);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        ask(sooner, b, 2);
        ask(sooner, a, 1);
        ask(later, d, 2);
        ask(later, b, 1);
        ask(bensSameRound, c, 1);
        for (UUID session : List.of(bensOtherRound, done, cancelled)) {
            ask(session, UUID.randomUUID(), 1);
        }
        link(marketer, ada, adaAccount).andExpect(status().isOk());

        // The exact body: any added field could tell EduPulse about the client
        prep(token(adaAccount)).andExpect(status().isOk()).andExpect(content().json(
                "{\"questionIds\":[\"%s\",\"%s\",\"%s\",\"%s\"]}".formatted(a, b, c, d),
                org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("no upcoming interview is an empty list; no link, an inactive candidate and an unlinked one are 404")
    void onlyLinkedActiveCandidates() throws Exception {
        prep(token(adaAccount)).andExpect(status().isNotFound());
        link(marketer, ada, adaAccount);
        prep(token(adaAccount)).andExpect(status().isOk()).andExpect(jsonPath("$.questionIds").isEmpty());

        ada = users.findById(ada.getId()).orElseThrow();
        ada.setActive(false);
        ada = users.save(ada);
        prep(token(adaAccount)).andExpect(status().isNotFound());
        ada.setActive(true);
        users.save(ada);

        perform(delete(path(ada)), login(marketer)).andExpect(status().isNoContent());
        prep(token(adaAccount)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("an EduPulse token opens this endpoint only, and an IMS token never does")
    void tokensDoNotCross() throws Exception {
        link(marketer, ada, adaAccount);
        String eduPulse = token(adaAccount);
        for (String path : List.of("/processes", "/sessions", "/questions", "/candidates", "/users/" + ada.getId(),
                "/auth/me", path(ada))) {
            perform(get(path), eduPulse).andExpect(status().isUnauthorized());
        }
        for (User user : List.of(ada, marketer)) {
            prep(login(user)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("refuses tokens that are missing, forged, expired, for another API or without the permission")
    void refusesOtherTokens() throws Exception {
        link(marketer, ada, adaAccount);
        Date later = Date.from(Instant.now().plusSeconds(600));
        RSAKey forged = new RSAKeyGenerator(2048).keyID(KEY.getKeyID()).generate();
        mockMvc.perform(get("/edupulse/prep")).andExpect(status().isUnauthorized());
        for (String token : List.of(
                sign(claims().expirationTime(later), forged),
                sign(claims().expirationTime(Date.from(Instant.now().minusSeconds(600))), KEY),
                sign(claims().expirationTime(later).audience("https://ims.test"), KEY),
                sign(claims().expirationTime(later).audience((String) null), KEY),
                sign(claims().expirationTime(later).issuer("https://other.auth0.com/"), KEY))) {
            prep(token).andExpect(status().isUnauthorized());
        }
        prep(sign(claims().expirationTime(later).claim("permissions", List.of("options:read")), KEY))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("admins and marketers link accounts; an account belongs to one candidate")
    void linking() throws Exception {
        perform(get(path(ada)), login(marketer)).andExpect(jsonPath("$.accountId").value(nullValue()));
        link(user(UserRole.ADMIN), ada, adaAccount).andExpect(status().isOk());
        link(marketer, ada, adaAccount).andExpect(status().isOk());
        perform(get(path(ada)), login(marketer)).andExpect(jsonPath("$.accountId").value(adaAccount));

        link(marketer, ben, adaAccount).andExpect(status().isConflict());
        link(marketer, supporter, account()).andExpect(status().isNotFound());
        for (String malformed : List.of("", "12345", "github|", "a b|1")) {
            link(marketer, ben, malformed).andExpect(status().isBadRequest());
        }
        for (User user : List.of(supporter, ada)) {
            link(user, ada, account()).andExpect(status().isForbidden());
            perform(get(path(ada)), login(user)).andExpect(status().isForbidden());
            perform(delete(path(ada)), login(user)).andExpect(status().isForbidden());
        }
        perform(get(path(ada)), login(marketer)).andExpect(jsonPath("$.accountId").value(adaAccount));
    }

    private ResultActions prep(String token) throws Exception {
        return perform(get("/edupulse/prep"), token);
    }

    private ResultActions link(User as, User candidate, String accountId) throws Exception {
        return perform(put(path(candidate)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + accountId + "\"}"), login(as));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private static String path(User candidate) {
        return "/candidates/" + candidate.getId() + "/edupulse-account";
    }

    private static String account() {
        return "github|" + UUID.randomUUID();
    }

    private void ask(UUID session, UUID question, int order) {
        SessionQuestion link = new SessionQuestion();
        link.setSessionId(session);
        link.setQuestionId(question);
        link.setDisplayOrder(order);
        link.setNotes("The client cares about latency");
        sessionQuestions.save(link);
    }

    private UUID client() {
        Client client = new Client();
        client.setName("EduPulse " + UUID.randomUUID());
        return clients.save(client).getId();
    }

    private UUID process(User candidate, UUID clientId) {
        InterviewProcess process = new InterviewProcess();
        process.setCandidateId(candidate.getId());
        process.setClientId(clientId);
        process.setMarketerId(marketer.getId());
        process.setTechnology("Java");
        return processes.save(process).getId();
    }

    private UUID session(UUID processId, String round, int inDays, SessionStatus status) {
        InterviewSession session = new InterviewSession();
        session.setProcessId(processId);
        session.setSupporterId(supporter.getId());
        session.setRound(round);
        session.setMode("Video");
        session.setDurationMinutes(60);
        session.setScheduledAt(Instant.now().plus(inDays, ChronoUnit.DAYS));
        session.setStatus(status);
        return sessions.save(session).getId();
    }

    private User user(UserRole role) {
        User user = new User();
        user.setName(role.name());
        user.setEmail("ep-" + UUID.randomUUID() + "@example.com");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRoles(Set.of(role));
        return users.save(user);
    }

    private String login(User user) throws Exception {
        String response = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(user.getEmail(), PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asString();
    }

    private String token(String subject) throws Exception {
        return sign(claims().subject(subject).expirationTime(Date.from(Instant.now().plusSeconds(600))), KEY);
    }

    private JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder().issuer(ISSUER).subject(adaAccount).audience(AUDIENCE)
                .claim("permissions", List.of("quiz:take"));
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey key() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer jwks() {
        try {
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/jwks.json", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
