package xyz.catuns.imp.api.questionbank;

import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.TestcontainersConfiguration;
import xyz.catuns.imp.api.apikey.ApiKeyAuthFilter;
import xyz.catuns.imp.api.config.CorrelationId;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.questionbank.dto.BatchGetResponse;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The question bank client against a fake bank: identity, correlation, errors, circuit, batching. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class QuestionBankClientTest {

    record Recorded(String method, String path, Map<String, List<String>> headers, String body) {
        String header(String name) {
            return headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name))
                    .map(e -> e.getValue().getFirst()).findFirst().orElse(null);
        }
    }

    record Answer(int status, String body) {
    }

    static final HttpServer bank;
    static final List<Recorded> requests = new CopyOnWriteArrayList<>();
    static volatile Function<Recorded, Answer> responder;

    static {
        try {
            bank = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        bank.createContext("/", exchange -> {
            Recorded recorded = new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    Map.copyOf(exchange.getRequestHeaders()),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            requests.add(recorded);
            Answer answer = responder.apply(recorded);
            byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        bank.start();
    }

    @DynamicPropertySource
    static void bankUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.question-bank.base-url",
                () -> "http://localhost:" + bank.getAddress().getPort());
    }

    @AfterAll
    static void stopBank() {
        bank.stop(0);
    }

    @Autowired QuestionBankClient client;
    @Autowired QuestionBank questionBank;
    @Autowired CircuitBreaker questionBankCircuitBreaker;
    @Autowired TokenIssuer tokenIssuer;
    @Autowired JwtKeys jwtKeys;
    @Autowired ObjectMapper objectMapper;

    private final UUID questionId = UUID.randomUUID();

    @BeforeEach
    void reset() {
        requests.clear();
        questionBankCircuitBreaker.reset();
        responder = recorded -> new Answer(200, question(questionId));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.remove(CorrelationId.MDC_KEY);
    }

    @Test
    void relaysTheSignedInUsersTokenAndCorrelationId() {
        String token = signIn(user(UserRole.SUPPORTER));
        MDC.put(CorrelationId.MDC_KEY, "corr-123");

        BankQuestion question = client.get(questionId);

        assertThat(question.id()).isEqualTo(questionId);
        assertThat(question.tags()).containsExactly("java");
        assertThat(question.isActive()).isTrue();
        Recorded sent = requests.getFirst();
        assertThat(sent.path()).isEqualTo("/api/v1/questions/" + questionId);
        assertThat(sent.header("Authorization")).isEqualTo("Bearer " + token);
        assertThat(sent.header(CorrelationId.HEADER)).isEqualTo("corr-123");
    }

    @Test
    void signsAShortLivedTokenForAnApiKeyCaller() {
        User owner = user(UserRole.SUPPORTER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                owner, null, List.of(new SimpleGrantedAuthority(ApiKeyAuthFilter.AI_AGENT_AUTHORITY))));

        client.get(questionId);

        String sent = requests.getFirst().header("Authorization").substring("Bearer ".length());
        Jwt jwt = jwtKeys.decoder().decode(sent);
        assertThat(jwt.getAudience()).containsExactly(BankTokenInterceptor.AUDIENCE);
        assertThat(jwt.getSubject()).isEqualTo(owner.getEmail());
        assertThat(jwt.getClaimAsString("uid")).isEqualTo(owner.getId().toString());
        assertThat(jwt.getClaimAsStringList("authorities")).containsExactly("ROLE_AI_AGENT");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isLessThanOrEqualTo(Duration.ofMinutes(5));
        assertThat(requests.getFirst().header(CorrelationId.HEADER)).isNotBlank();
    }

    @Test
    void signsATokenForAnMcpOAuthCallerInsteadOfRelayingIt() {
        User owner = user(UserRole.SUPPORTER);
        // An MCP access token: IMS's key, but the authorization server's issuer and the MCP audience.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("http://localhost").subject(owner.getEmail()).audience(List.of("http://localhost"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("uid", owner.getId().toString()).claim("scope", List.of("mcp")).claim("client_id", "ims_test")
                .build();
        String accessToken = jwtKeys.encoder().encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId(jwtKeys.keyId()).build(), claims)).getTokenValue();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwtKeys.decoder().decode(accessToken),
                List.of(new SimpleGrantedAuthority(ApiKeyAuthFilter.AI_AGENT_AUTHORITY)), owner.getEmail()));

        client.get(questionId);

        String sent = requests.getFirst().header("Authorization").substring("Bearer ".length());
        assertThat(sent).isNotEqualTo(accessToken);
        Jwt jwt = jwtKeys.decoder().decode(sent);
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ims");
        assertThat(jwt.getAudience()).containsExactly(BankTokenInterceptor.AUDIENCE);
        assertThat(jwt.getSubject()).isEqualTo(owner.getEmail());
        assertThat(jwt.getClaimAsString("uid")).isEqualTo(owner.getId().toString());
        assertThat(jwt.getClaimAsStringList("authorities")).containsExactly("ROLE_AI_AGENT");
    }

    @Test
    void refusesToCallWithoutACaller() {
        assertThatThrownBy(() -> client.get(questionId)).isInstanceOf(IllegalStateException.class);
        assertThat(requests).isEmpty();
    }

    @Test
    void bankErrorsKeepTheirStatusAndCode() {
        signIn(user(UserRole.SUPPORTER));
        responder = recorded -> new Answer(404,
                "{\"code\":\"QUESTION_NOT_FOUND\",\"message\":\"No question with this ID.\",\"details\":{\"id\":\"x\"}}");

        assertThatThrownBy(() -> client.get(questionId))
                .isInstanceOfSatisfying(QuestionBankException.class, e -> {
                    assertThat(e).isNotInstanceOf(QuestionBankUnavailableException.class);
                    assertThat(e.status()).isEqualTo(404);
                    assertThat(e.code()).isEqualTo("QUESTION_NOT_FOUND");
                    assertThat(e.getMessage()).isEqualTo("No question with this ID.");
                    assertThat(e.details()).containsEntry("id", "x");
                });
    }

    @Test
    void aRefusedTokenIsAnOutageNotTheUsersFault() {
        signIn(user(UserRole.SUPPORTER));
        responder = recorded -> new Answer(401, "{\"code\":\"UNAUTHENTICATED\",\"message\":\"no\"}");

        assertThatThrownBy(() -> client.get(questionId)).isInstanceOf(QuestionBankUnavailableException.class);
    }

    @Test
    void theCircuitOpensAfterHalfOfTenCallsFail() {
        signIn(user(UserRole.SUPPORTER));
        responder = recorded -> new Answer(500, "{\"code\":\"INTERNAL\",\"message\":\"boom\"}");

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> client.get(questionId)).isInstanceOf(QuestionBankUnavailableException.class);
        }
        assertThat(questionBankCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThatThrownBy(() -> client.get(questionId))
                .isInstanceOf(QuestionBankUnavailableException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
        assertThat(requests).hasSize(10);
    }

    @Test
    void clientErrorsDoNotOpenTheCircuit() {
        signIn(user(UserRole.SUPPORTER));
        responder = recorded -> new Answer(422, "{\"code\":\"QUESTION_RETIRED\",\"message\":\"retired\"}");

        for (int i = 0; i < 12; i++) {
            assertThatThrownBy(() -> client.get(questionId)).isInstanceOf(QuestionBankException.class);
        }
        assertThat(questionBankCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void getAllSplitsIntoBatchesOfTwoHundredInOrder() {
        signIn(user(UserRole.SUPPORTER));
        responder = this::echoBatch;
        List<UUID> ids = IntStream.range(0, 450).mapToObj(i -> UUID.randomUUID()).toList();
        List<UUID> withRepeat = new ArrayList<>(ids);
        withRepeat.add(ids.getFirst());

        BatchGetResponse response = questionBank.getAll(withRepeat);

        assertThat(requests).hasSize(3);
        assertThat(requests).allSatisfy(r -> {
            assertThat(r.path()).isEqualTo("/api/v1/questions:batch-get");
            assertThat(objectMapper.readTree(r.body()).get("ids").size()).isLessThanOrEqualTo(200);
            assertThat(objectMapper.readTree(r.body()).get("include").get(0).asString()).isEqualTo("tags");
        });
        assertThat(response.items()).extracting(BankQuestion::id).containsExactlyElementsOf(ids);
    }

    @Test
    void searchSendsItsQuery() {
        signIn(user(UserRole.SUPPORTER));
        responder = recorded -> new Answer(200, "{\"items\":[" + question(questionId) + "],\"page\":0,\"size\":20,\"total\":1}");

        assertThat(client.search("java memory", "java,jvm", "any", null, 0, 20).items()).hasSize(1);

        assertThat(requests.getFirst().path())
                .isEqualTo("/api/v1/questions?q=java%20memory&tags=java%2Cjvm&tagMode=any&page=0&size=20");
    }

    private Answer echoBatch(Recorded recorded) {
        JsonNode ids = objectMapper.readTree(recorded.body()).get("ids");
        List<String> items = new ArrayList<>();
        ids.forEach(id -> items.add(question(UUID.fromString(id.asString()))));
        return new Answer(200, "{\"items\":[" + String.join(",", items) + "],\"missing\":[]}");
    }

    private String signIn(User user) {
        String token = tokenIssuer.issue(UsernamePasswordAuthenticationToken.authenticated(
                user, null, user.getAuthorities())).value();
        Jwt jwt = jwtKeys.decoder().decode(token);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority(user.getRoles().iterator().next().authority()))));
        return token;
    }

    private static User user(UserRole role) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("bank-client-" + role.name().toLowerCase() + "@example.com");
        user.setName("Bank Client");
        user.setRoles(java.util.Set.of(role));
        return user;
    }

    private static String question(UUID id) {
        return "{\"id\":\"" + id + "\",\"version\":1,\"body\":\"Explain the JMM.\",\"tags\":[\"java\"],"
                + "\"isActive\":true,\"createdAt\":\"2026-12-15T22:30:00Z\","
                + "\"createdBy\":\"0c9d9a0e-9a0d-4f6b-8f3a-5d9a0a7d1e22\",\"intensity\":null}";
    }
}
