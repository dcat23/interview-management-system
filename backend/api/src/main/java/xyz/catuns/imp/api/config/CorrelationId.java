package xyz.catuns.imp.api.config;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/** The request's correlation ID, as the question bank and the onboarding platform use it. */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";

    /** Caller-supplied IDs are kept only if they are short and safe to log. */
    private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9._:-]{1,128}");

    private CorrelationId() {
    }

    public static String resolve(String incoming) {
        return incoming != null && ACCEPTED.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
    }

    /** The current request's ID, or null outside a request. */
    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
