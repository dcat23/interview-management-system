package xyz.catuns.imp.api.proposal;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.imp.api.common.dto.PageResponse;
import xyz.catuns.imp.api.proposal.dto.ApproveProposalRequest;
import xyz.catuns.imp.api.proposal.dto.BulkApplyRequest;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse;
import xyz.catuns.imp.api.proposal.dto.BulkCheckRequest;
import xyz.catuns.imp.api.proposal.dto.BulkCheckResponse;
import xyz.catuns.imp.api.proposal.dto.CheckProposalRequest;
import xyz.catuns.imp.api.proposal.dto.CreateProposalRequest;
import xyz.catuns.imp.api.proposal.dto.ProposalCheckResponse;
import xyz.catuns.imp.api.proposal.dto.ProposalResponse;
import xyz.catuns.imp.api.proposal.dto.RejectProposalRequest;
import xyz.catuns.imp.api.proposal.entity.ProposalStatus;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
class QuestionProposalController {

    private final QuestionProposalService proposalService;
    private final BulkProposalService bulkProposalService;

    @PostMapping("/question-proposals/check")
    ProposalCheckResponse check(@Valid @RequestBody CheckProposalRequest request) {
        return proposalService.check(request);
    }

    /** The bulk upload's review list: per row, what was found and the proposed action. Saves nothing. */
    @PostMapping("/question-proposals/bulk/check")
    BulkCheckResponse checkBulk(@Valid @RequestBody BulkCheckRequest request) {
        return proposalService.checkBulk(request);
    }

    /** Applies the uploader's choice for each row of the review list; each row on its own. */
    @PostMapping("/question-proposals/bulk")
    BulkApplyResponse applyBulk(@Valid @RequestBody BulkApplyRequest request, Authentication authentication) {
        return bulkProposalService.apply(request, authentication);
    }

    /** 201 for a new proposal; 200 with the pending one when the same draft is already waiting. */
    @PostMapping("/question-proposals")
    ResponseEntity<ProposalResponse> submit(@Valid @RequestBody CreateProposalRequest request,
                                            Authentication authentication) {
        QuestionProposalService.Submitted submitted = proposalService.submit(request, authentication);
        return ResponseEntity.status(submitted.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(submitted.proposal());
    }

    @GetMapping("/question-proposals")
    PageResponse<ProposalResponse> list(@RequestParam(required = false) ProposalStatus status,
                                        @PageableDefault(sort = "createdAt", direction = Sort.Direction.ASC)
                                        Pageable pageable) {
        return PageResponse.from(proposalService.list(status, pageable));
    }

    @GetMapping("/question-proposals/{id}")
    ProposalResponse get(@PathVariable UUID id) {
        return proposalService.get(id);
    }

    @PostMapping("/question-proposals/{id}/approve")
    ProposalResponse approve(@PathVariable UUID id, @RequestBody(required = false) ApproveProposalRequest request,
                             Authentication authentication) {
        return proposalService.approve(id, request, authentication);
    }

    @PostMapping("/question-proposals/{id}/reject")
    ProposalResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectProposalRequest request,
                            Authentication authentication) {
        return proposalService.reject(id, request, authentication);
    }

    @GetMapping("/sessions/{sessionId}/question-proposals")
    List<ProposalResponse> listBySession(@PathVariable UUID sessionId) {
        return proposalService.listBySession(sessionId);
    }
}
