package xyz.catuns.imp.api.proposal;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Ahead of base's GlobalExceptionHandler, which would answer 500. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ProposalExceptionHandler {

    @ExceptionHandler(ClientNameBlockedException.class)
    ProblemDetail clientNameBlocked(ClientNameBlockedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
        problem.setProperty("code", "CLIENT_NAME_IN_QUESTION");
        problem.setProperty("hits", e.getHits());
        return problem;
    }
}
