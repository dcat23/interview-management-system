package xyz.catuns.imp.api.questionbank;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Bank errors as IMS answers: the bank's status and message, with its code; 503 when it is
 * unavailable. Ahead of base's GlobalExceptionHandler, which would answer 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class QuestionBankExceptionHandler {

    @ExceptionHandler(QuestionBankException.class)
    ProblemDetail questionBank(QuestionBankException e) {
        HttpStatus status = HttpStatus.resolve(e.status());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                status == null ? HttpStatus.BAD_GATEWAY : status, e.getMessage());
        problem.setProperty("code", e.code());
        if (!e.details().isEmpty()) {
            problem.setProperty("details", e.details());
        }
        return problem;
    }
}
