package xyz.catuns.imp.api.mcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.catuns.imp.api.question.SessionQuestionService;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.dto.SessionQuestionResponse;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Proves {@code link_existing_question}, which must remain write-gated (see {@link McpToolConfig}),
 * delegates to {@link SessionQuestionService#link} with the request built from the tool arguments,
 * as the REST {@code POST /sessions/{sessionId}/questions} does.
 */
@ExtendWith(MockitoExtension.class)
class QuestionWriteToolsTest {

    @Mock SessionQuestionService sessionQuestionService;

    @InjectMocks QuestionWriteTools questionWriteTools;

    @Test
    void linkExistingQuestion_linksViaLink() {
        UUID sessionId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        SessionQuestionResponse expected = new SessionQuestionResponse(UUID.randomUUID(), sessionId, questionId, 2,
                "asked as a follow-up", Instant.now(), "Spring", "Explain bean scopes.");
        when(sessionQuestionService.link(eq(sessionId), any(LinkQuestionRequest.class))).thenReturn(expected);

        SessionQuestionResponse actual = questionWriteTools.linkExistingQuestion(sessionId, questionId, 2,
                "asked as a follow-up");

        assertThat(actual).isSameAs(expected);
        verify(sessionQuestionService).link(sessionId, new LinkQuestionRequest(questionId, 2, "asked as a follow-up"));
        verifyNoMoreInteractions(sessionQuestionService);
    }
}
