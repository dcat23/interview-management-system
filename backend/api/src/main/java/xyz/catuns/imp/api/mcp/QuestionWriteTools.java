package xyz.catuns.imp.api.mcp;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.question.SessionQuestionService;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.dto.SessionQuestionResponse;

import java.util.UUID;

/**
 * The write MCP tool for an existing question: link it to a session. It delegates to
 * {@link SessionQuestionService#link}, so {@code @PreAuthorize} (ROLE_AI_AGENT, unscoped to the
 * issuing supporter's own assignments — see the authentication story) is the same as for the REST
 * {@code POST /sessions/{sessionId}/questions}. New questions go through {@link ProposalTools}.
 * Delete/unlink, question update, status transitions, feedback, and user/client mutation are
 * deliberately not exposed here.
 */
@Component
@RequiredArgsConstructor
public class QuestionWriteTools {

    private final SessionQuestionService sessionQuestionService;

    @Tool(name = "link_existing_question", description = "Link a question that already exists in the question "
            + "bank to a session, without creating a new one. Use this after search_questions finds a matching "
            + "question, to avoid creating a duplicate.")
    public SessionQuestionResponse linkExistingQuestion(
            @ToolParam(description = "The session's id.") UUID sessionId,
            @ToolParam(description = "The id of the existing, active question to link, as returned by "
                    + "search_questions.") UUID questionId,
            @ToolParam(description = "Optional display order within the session's question list.",
                    required = false) Integer displayOrder,
            @ToolParam(description = "Optional free-text note about this question in the context of the "
                    + "session.", required = false) String notes) {
        return sessionQuestionService.link(sessionId, new LinkQuestionRequest(questionId, displayOrder, notes));
    }
}
