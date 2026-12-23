package xyz.catuns.imp.api.questionbank;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * An in-memory question bank for IMS tests, following the bank's REST reference closely enough
 * for IMS's calls: create, body update, tags, retire, get, batch-get, search. Writes need a token
 * whose authorities the bank maps to a write role (ROLE_ADMIN, ROLE_REVIEWER); signatures are not
 * checked. {@link #down} makes every call answer 503.
 */
public class FakeQuestionBank {

    public record Question(UUID id, int version, String body, List<String> tags, boolean active,
                           Instant createdAt, UUID createdBy) {
    }

    public record Call(String method, String path, JsonNode claims) {
    }

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final HttpServer server;
    public final Map<UUID, Question> questions = new ConcurrentHashMap<>();
    public final List<Call> calls = new CopyOnWriteArrayList<>();
    public volatile boolean down;

    public FakeQuestionBank() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
    }

    public void reset() {
        questions.clear();
        calls.clear();
        down = false;
    }

    private void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getRawPath();
        JsonNode claims = claims(exchange.getRequestHeaders().getFirst("Authorization"));
        calls.add(new Call(method, path, claims));
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (down) {
                send(exchange, 503, error("SERVICE_UNAVAILABLE", "Down for the test"));
                return;
            }
            if (claims == null) {
                send(exchange, 401, error("UNAUTHENTICATED", "No token"));
                return;
            }
            route(exchange, method, path, body, claims);
        } catch (RuntimeException e) {
            send(exchange, 500, error("INTERNAL", String.valueOf(e)));
        }
    }

    private void route(HttpExchange exchange, String method, String path, String body, JsonNode claims)
            throws IOException {
        String[] parts = path.split("/");
        if (method.equals("POST") && path.equals("/api/v1/questions")) {
            if (!writer(claims)) {
                send(exchange, 403, error("FORBIDDEN", "Not allowed to add questions"));
                return;
            }
            JsonNode request = JSON.readTree(body);
            Question question = new Question(UUID.randomUUID(), 1, request.get("body").asString().trim(),
                    strings(request.get("tags")), true, Instant.now(),
                    claims.hasNonNull("uid") ? UUID.fromString(claims.get("uid").asString()) : null);
            questions.put(question.id(), question);
            send(exchange, 201, write(question, true));
        } else if (method.equals("POST") && path.equals("/api/v1/questions:batch-get")) {
            JsonNode request = JSON.readTree(body);
            ObjectNode response = JSON.createObjectNode();
            ArrayNode items = response.putArray("items");
            ArrayNode missing = response.putArray("missing");
            request.get("ids").forEach(id -> {
                Question q = questions.get(UUID.fromString(id.asString()));
                if (q == null) {
                    missing.add(id.asString());
                } else {
                    items.add(write(q, true));
                }
            });
            send(exchange, 200, response);
        } else if (method.equals("GET") && path.equals("/api/v1/questions")) {
            search(exchange);
        } else if (parts.length >= 5 && parts[3].equals("questions")) {
            Question question = questions.get(UUID.fromString(parts[4]));
            if (question == null) {
                send(exchange, 404, error("QUESTION_NOT_FOUND", "No question with this ID."));
                return;
            }
            String tail = parts.length > 5 ? parts[5] : "";
            if (method.equals("GET") && tail.isEmpty()) {
                send(exchange, 200, write(question, true));
                return;
            }
            if (!writer(claims)) {
                send(exchange, 403, error("FORBIDDEN", "Not allowed"));
                return;
            }
            if (method.equals("POST") && tail.equals("retire")) {
                question = new Question(question.id(), question.version(), question.body(), question.tags(), false,
                        question.createdAt(), question.createdBy());
            } else if (!question.active()) {
                send(exchange, 422, error("QUESTION_RETIRED", "The question is retired."));
                return;
            } else if (method.equals("PUT") && tail.isEmpty()) {
                String text = JSON.readTree(body).get("body").asString().trim();
                if (!text.equals(question.body())) {
                    question = new Question(question.id(), question.version() + 1, text, question.tags(),
                            true, question.createdAt(), question.createdBy());
                }
            } else if (method.equals("PUT") && tail.equals("tags")) {
                question = new Question(question.id(), question.version(), question.body(),
                        strings(JSON.readTree(body).get("tags")), true, question.createdAt(), question.createdBy());
            } else {
                send(exchange, 404, error("NOT_FOUND", path));
                return;
            }
            questions.put(question.id(), question);
            send(exchange, 200, write(question, true));
        } else {
            send(exchange, 404, error("NOT_FOUND", path));
        }
    }

    private void search(HttpExchange exchange) throws IOException {
        Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
        String q = query.get("q");
        List<String> tags = query.containsKey("tags") ? Arrays.asList(query.get("tags").split(",")) : List.of();
        boolean includeRetired = Boolean.parseBoolean(query.getOrDefault("includeRetired", "false"));
        int page = Integer.parseInt(query.getOrDefault("page", "0"));
        int size = Integer.parseInt(query.getOrDefault("size", "20"));
        List<Question> found = new ArrayList<>(questions.values().stream()
                .filter(question -> includeRetired || question.active())
                // Any word matches; "or" is websearch_to_tsquery's operator, not a word.
                .filter(question -> q == null || Arrays.stream(q.toLowerCase(Locale.ROOT).split("\\s+"))
                        .filter(word -> !word.equals("or"))
                        .anyMatch(word -> question.body().toLowerCase(Locale.ROOT).contains(word)))
                .filter(question -> tags.stream().allMatch(t -> question.tags().stream().anyMatch(t::equalsIgnoreCase)))
                .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
                .toList());
        ObjectNode response = JSON.createObjectNode();
        ArrayNode items = response.putArray("items");
        found.stream().skip((long) page * size).limit(size).forEach(question -> items.add(write(question, false)));
        response.put("page", page).put("size", size).put("total", found.size());
        send(exchange, 200, response);
    }

    private static boolean writer(JsonNode claims) {
        List<String> authorities = strings(claims.get("authorities"));
        return authorities.contains("ROLE_ADMIN") || authorities.contains("ROLE_REVIEWER");
    }

    private static ObjectNode write(Question question, boolean full) {
        ObjectNode node = JSON.createObjectNode();
        node.put("id", question.id().toString()).put("version", question.version()).put("body", question.body());
        ArrayNode tags = node.putArray("tags");
        question.tags().forEach(tags::add);
        node.put("isActive", question.active());
        if (full) {
            node.put("createdAt", question.createdAt().toString());
            node.put("createdBy", question.createdBy() == null ? null : question.createdBy().toString());
        } else {
            node.putNull("rank");
        }
        return node;
    }

    private static ObjectNode error(String code, String message) {
        return JSON.createObjectNode().put("code", code).put("message", message);
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        if (array != null) {
            array.forEach(value -> values.add(value.asString()));
        }
        return values;
    }

    private static JsonNode claims(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String[] parts = authorization.substring(7).split("\\.");
        return parts.length < 2 ? null : JSON.readTree(Base64.getUrlDecoder().decode(parts[1]));
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> values = new LinkedHashMap<>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                int eq = pair.indexOf('=');
                values.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return values;
    }

    private static void send(HttpExchange exchange, int status, JsonNode body) throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
