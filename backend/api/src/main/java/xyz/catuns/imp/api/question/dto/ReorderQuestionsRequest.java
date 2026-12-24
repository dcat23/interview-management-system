package xyz.catuns.imp.api.question.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/** The session's question IDs in their new order. */
public record ReorderQuestionsRequest(
        @NotEmpty List<@NotNull UUID> questionIds
) {}
