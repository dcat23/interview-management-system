package xyz.catuns.imp.api.proposal;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import xyz.catuns.imp.api.proposal.dto.BulkApplyRequest;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse.Outcome;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse.Result;
import xyz.catuns.imp.api.proposal.dto.CreateProposalRequest;
import xyz.catuns.imp.api.question.SessionQuestionService;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Applies the uploader's choices from a bulk review list ({@link QuestionProposalService#checkBulk}):
 * each row is sent for review, linked to an existing question, or skipped. Nothing reaches the
 * bank here; proposals wait for a reviewer as usual. Not transactional itself, so every row is
 * its own transaction and one failure does not undo the others.
 */
@Service
@RequiredArgsConstructor
public class BulkProposalService {

    private final QuestionProposalService proposalService;
    private final SessionQuestionService sessionQuestionService;

    @PreAuthorize(QuestionProposalService.PROPOSER)
    public BulkApplyResponse apply(BulkApplyRequest request, Authentication authentication) {
        List<Result> results = new ArrayList<>(request.rows().size());
        for (int i = 0; i < request.rows().size(); i++) {
            results.add(applyRow(i, request.sessionId(), request.rows().get(i), authentication));
        }
        return BulkApplyResponse.from(results);
    }

    private Result applyRow(int index, UUID sessionId, BulkApplyRequest.Row row, Authentication authentication) {
        if (row == null || row.choice() == null) {
            return failed(index, "choice is required", null);
        }
        try {
            return switch (row.choice()) {
                case SKIP -> new Result(index, Outcome.SKIPPED, null, null, null, null);
                case LINK -> {
                    if (row.questionId() == null) {
                        yield failed(index, "questionId is required to link", null);
                    }
                    sessionQuestionService.link(sessionId,
                            new LinkQuestionRequest(row.questionId(), row.displayOrder(), row.notes()));
                    yield new Result(index, Outcome.LINKED, null, row.questionId(), null, null);
                }
                case PROPOSE -> {
                    if (row.body() == null || row.body().isBlank()) {
                        yield failed(index, "Question text is required", null);
                    }
                    QuestionProposalService.Submitted submitted = proposalService.submit(
                            new CreateProposalRequest(sessionId, row.body(), row.tags(), row.notes(),
                                    row.displayOrder()), authentication);
                    yield new Result(index, submitted.created() ? Outcome.PROPOSED : Outcome.ALREADY_PENDING,
                            submitted.proposal().id(), null, null, null);
                }
            };
        } catch (ClientNameBlockedException e) {
            return failed(index, e.getMessage(), "CLIENT_NAME_IN_QUESTION");
        } catch (AccessDeniedException e) {
            // The batch was allowed as a whole; a refusal here is the caller's, not one row's.
            throw e;
        } catch (RuntimeException e) {
            return failed(index, e.getMessage(), null);
        }
    }

    private static Result failed(int index, String error, String code) {
        return new Result(index, Outcome.FAILED, null, null, error, code);
    }
}
