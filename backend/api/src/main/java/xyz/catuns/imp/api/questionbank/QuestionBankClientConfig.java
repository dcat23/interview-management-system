package xyz.catuns.imp.api.questionbank;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;
import tools.jackson.databind.ObjectMapper;
import xyz.catuns.imp.api.config.CorrelationId;
import xyz.catuns.spring.jwt.core.token.TokenIssuer;

import java.time.Duration;
import java.util.UUID;

/**
 * The {@value #GROUP} HTTP service group. Its base URL and timeouts are
 * {@code spring.http.serviceclient.question-bank.*}; this adds, to every call:
 * <ol>
 *   <li>{@code X-Correlation-ID}, the current request's (or a new one);</li>
 *   <li>the caller's identity ({@link BankTokenInterceptor});</li>
 *   <li>a circuit breaker: sliding window 10 calls, opens at 50% failures, half-opens after
 *       10 seconds (the services' shared setting);</li>
 *   <li>the bank's error envelope as exceptions ({@link QuestionBankErrors}).</li>
 * </ol>
 */
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = QuestionBankClientConfig.GROUP, types = QuestionBankClient.class)
public class QuestionBankClientConfig {

    public static final String GROUP = "question-bank";

    @Bean
    CircuitBreaker questionBankCircuitBreaker() {
        return CircuitBreaker.of(GROUP, CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build());
    }

    @Bean
    RestClientHttpServiceGroupConfigurer questionBankGroupConfigurer(TokenIssuer tokenIssuer,
                                                                     @Value("${jwt.issuer}") String userTokenIssuer,
                                                                     CircuitBreaker questionBankCircuitBreaker,
                                                                     ObjectMapper objectMapper) {
        BankTokenInterceptor token = new BankTokenInterceptor(tokenIssuer, userTokenIssuer);
        CircuitBreakerInterceptor circuitBreaker = new CircuitBreakerInterceptor(questionBankCircuitBreaker);
        QuestionBankErrors errors = new QuestionBankErrors(objectMapper);
        return groups -> groups.filterByName(GROUP).forEachClient((group, builder) -> builder
                .requestInterceptor((request, body, execution) -> {
                    String correlationId = CorrelationId.current();
                    request.getHeaders().set(CorrelationId.HEADER,
                            correlationId != null ? correlationId : UUID.randomUUID().toString());
                    return execution.execute(request, body);
                })
                .requestInterceptor(token)
                .requestInterceptor(circuitBreaker)
                .defaultStatusHandler(HttpStatusCode::isError, errors));
    }
}
