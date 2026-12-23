package xyz.catuns.imp.api.questionbank.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A bank question at one version. {@code tags} is null from batch-get unless asked for;
 * {@code rank} is set only by a search with a query. See the bank's rest-api-reference.md.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BankQuestion(
        UUID id,
        int version,
        String body,
        List<String> tags,
        boolean isActive,
        Instant createdAt,
        UUID createdBy,
        Double rank
) {
}
