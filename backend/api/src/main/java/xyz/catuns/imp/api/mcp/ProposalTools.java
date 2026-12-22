package xyz.catuns.imp.api.mcp;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.proposal.BulkProposalService;
import xyz.catuns.imp.api.proposal.QuestionProposalService;
import xyz.catuns.imp.api.proposal.dto.BulkApplyRequest;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse;
import xyz.catuns.imp.api.proposal.dto.BulkCheckRequest;
import xyz.catuns.imp.api.proposal.dto.BulkCheckResponse;
import xyz.catuns.imp.api.proposal.dto.BulkProposalRow;
import xyz.catuns.imp.api.proposal.dto.ProposalResponse;

import java.util.List;
import java.util.UUID;

/**
 * MCP tools for adding new questions the reviewed way: check drafts against existing questions
 * and client names, send them for review, and see what waits or was rejected. They delegate to
 * the services behind {@code POST /question-proposals/bulk/check}, {@code POST /question-proposals/bulk}
 * and {@code GET /sessions/{id}/question-proposals}, so {@code @PreAuthorize} and the per-row
 * behavior are the same as over REST. Nothing reaches the question bank until a reviewer approves.
 */
@Component
@RequiredArgsConstructor
public class ProposalTools {

    private final QuestionProposalService proposalService;
    private final BulkProposalService bulkProposalService;

    /** A new question for review, as the agent sends it. */
    public record ProposedQuestion(
            @ToolParam(description = "The question text. Keep client names and other client details out "
                    + "of it: put them in notes.") String body,
            @ToolParam(description = "Topic tags, e.g. [\"spring\", \"ioc\"]. Omit to use the session's "
                    + "technology.", required = false) List<String> tags,
            @ToolParam(description = "Notes for this session, where client details belong.", required = false)
            String notes,
            @ToolParam(description = "Position in the session's question list once approved.", required = false)
            Integer displayOrder) {
    }

    @Tool(name = "check_new_questions", description = "Check draft questions for a session before proposing "
            + "them. Saves nothing. For each draft it returns close existing questions, client names found "
            + "in the text or tags, and an action: PROPOSE (nothing like it: call propose_questions), LINK "
            + "(the same question exists: call link_existing_question with questionId), ALREADY_LINKED, "
            + "ALREADY_PENDING (already waiting for review), DUPLICATE (repeats an earlier draft), BLOCKED "
            + "(names a client: move the detail into notes and check again) or INVALID. If a close match "
            + "asks the same thing, link it instead of proposing. At most 100 drafts.")
    public BulkCheckResponse checkNewQuestions(
            @ToolParam(description = "The session's id.") UUID sessionId,
            @ToolParam(description = "The drafts to check; notes are not checked for client names.")
            List<ProposedQuestion> questions) {
        return proposalService.checkBulk(new BulkCheckRequest(sessionId, questions.stream()
                .map(q -> new BulkProposalRow(q.body(), q.tags(), q.notes()))
                .toList()));
    }

    @Tool(name = "propose_questions", description = "Send new questions for review for a session. A reviewer "
            + "approves each one into the question bank, and it is linked to the session then; until then "
            + "it is not in list_session_questions. Call check_new_questions first, and link existing "
            + "questions with link_existing_question instead of proposing them again. Each question is "
            + "handled on its own: one naming a client (code CLIENT_NAME_IN_QUESTION) fails without "
            + "affecting the rest; the same draft sent twice is ALREADY_PENDING. At most 100 questions.")
    public BulkApplyResponse proposeQuestions(
            @ToolParam(description = "The session's id.") UUID sessionId,
            @ToolParam(description = "The questions to send for review.") List<ProposedQuestion> questions) {
        return bulkProposalService.apply(new BulkApplyRequest(sessionId, questions.stream()
                .map(q -> new BulkApplyRequest.Row(BulkApplyRequest.Choice.PROPOSE, null, q.body(), q.tags(),
                        q.notes(), q.displayOrder()))
                .toList()), currentAuthentication());
    }

    @Tool(name = "list_session_proposals", description = "The questions proposed for a session, newest first: "
            + "status PENDING (waiting for a reviewer), APPROVED (now linked; createdQuestionId) or REJECTED "
            + "(with rejectionReason).")
    public List<ProposalResponse> listSessionProposals(@ToolParam(description = "The session's id.") UUID sessionId) {
        return proposalService.listBySession(sessionId);
    }

    private static Authentication currentAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
