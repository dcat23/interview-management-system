package xyz.catuns.imp.api.questionbank;

import java.util.Map;

/**
 * An error answer from the question bank, with its envelope: {@code code} (such as
 * QUESTION_NOT_FOUND), message and details. {@code status} is the bank's HTTP status.
 */
public class QuestionBankException extends RuntimeException {

    private final int status;
    private final String code;
    private final Map<String, Object> details;

    public QuestionBankException(int status, String code, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details == null ? Map.of() : details;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Map<String, Object> details() {
        return details;
    }
}
