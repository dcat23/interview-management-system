package xyz.catuns.imp.api.questionbank;

import java.util.Map;

/**
 * The bank could not answer: unreachable, a 5xx, the circuit open, or IMS's token refused
 * (a trust misconfiguration, not the user's fault). IMS answers 503, or serves cached text.
 */
public class QuestionBankUnavailableException extends QuestionBankException {

    public QuestionBankUnavailableException(String message, Throwable cause) {
        super(503, "QUESTION_BANK_UNAVAILABLE", message, Map.of());
        if (cause != null) {
            initCause(cause);
        }
    }
}
