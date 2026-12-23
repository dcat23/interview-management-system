package xyz.catuns.imp.api.questionbank;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;

/**
 * Turns the bank's error answers ({@code {code, message, correlationId, details}}) into
 * exceptions. 5xx and 401 become {@link QuestionBankUnavailableException}: a 401 means the
 * bank did not accept IMS's token, which is a trust misconfiguration, not the user's fault.
 */
@Slf4j
class QuestionBankErrors implements RestClient.ResponseSpec.ErrorHandler {

    private final ObjectMapper objectMapper;

    QuestionBankErrors(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpRequest request, ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        byte[] body = response.getBody().readAllBytes();
        String code = null;
        String message = null;
        Map<String, Object> details = Map.of();
        try {
            JsonNode error = objectMapper.readTree(body);
            code = text(error, "code");
            message = text(error, "message");
            if (error.has("details") && error.get("details").isObject()) {
                details = objectMapper.convertValue(error.get("details"), Map.class);
            }
        } catch (JacksonException ignored) {
            // not the bank's envelope (a proxy page, say)
        }
        String summary = request.getMethod() + " " + request.getURI().getPath() + " answered " + status
                + (code == null ? "" : " " + code);
        if (status >= 500 || status == 401) {
            log.warn("Question bank call failed: {}{}", summary, message == null ? "" : ": " + message);
            throw new QuestionBankUnavailableException("The question bank is unavailable", null);
        }
        throw new QuestionBankException(status, code == null ? "QUESTION_BANK_ERROR" : code,
                message == null ? summary : message, details);
    }

    private static String text(JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asString() : null;
    }
}
