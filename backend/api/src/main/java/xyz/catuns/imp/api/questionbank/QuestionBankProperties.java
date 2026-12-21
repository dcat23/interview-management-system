package xyz.catuns.imp.api.questionbank;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code ims.question-bank.enabled}: serve questions from the question bank instead of IMS's
 * own {@code questions} table (migration step 6). Off by default; the old path stays until the
 * results have been compared and the flag is removed (step 7).
 */
@ConfigurationProperties(prefix = "ims.question-bank")
public record QuestionBankProperties(boolean enabled) {
}
