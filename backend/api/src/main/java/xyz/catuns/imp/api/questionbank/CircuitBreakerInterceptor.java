package xyz.catuns.imp.api.questionbank;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Wraps every bank call in a Resilience4j circuit breaker. Failures are I/O errors and 5xx
 * answers; 4xx answers are the bank working. While the circuit is open, calls fail at once with
 * {@link QuestionBankUnavailableException}, without reaching the bank.
 */
public class CircuitBreakerInterceptor implements ClientHttpRequestInterceptor {

    private final CircuitBreaker circuitBreaker;

    public CircuitBreakerInterceptor(CircuitBreaker circuitBreaker) {
        this.circuitBreaker = circuitBreaker;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        try {
            circuitBreaker.acquirePermission();
        } catch (CallNotPermittedException e) {
            throw new QuestionBankUnavailableException("The question bank is unavailable (circuit open)", e);
        }
        long start = System.nanoTime();
        ClientHttpResponse response;
        try {
            response = execution.execute(request, body);
        } catch (IOException e) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, e);
            throw new QuestionBankUnavailableException("The question bank is unreachable", e);
        }
        if (response.getStatusCode().is5xxServerError()) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS,
                    new IOException("HTTP " + response.getStatusCode().value()));
        } else {
            circuitBreaker.onSuccess(System.nanoTime() - start, TimeUnit.NANOSECONDS);
        }
        return response;
    }
}
