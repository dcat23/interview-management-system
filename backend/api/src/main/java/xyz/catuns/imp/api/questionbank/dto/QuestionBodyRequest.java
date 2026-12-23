package xyz.catuns.imp.api.questionbank.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Create ({@code body} and {@code tags}) or a body change ({@code body} only). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record QuestionBodyRequest(String body, List<String> tags) {
}
