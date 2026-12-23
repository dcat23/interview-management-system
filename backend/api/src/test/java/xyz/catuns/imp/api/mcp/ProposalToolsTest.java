package xyz.catuns.imp.api.mcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.catuns.imp.api.proposal.BulkProposalService;
import xyz.catuns.imp.api.proposal.QuestionProposalService;
import xyz.catuns.imp.api.proposal.dto.BulkApplyRequest;
import xyz.catuns.imp.api.proposal.dto.BulkApplyResponse;
import xyz.catuns.imp.api.proposal.dto.BulkCheckRequest;
import xyz.catuns.imp.api.proposal.dto.BulkCheckResponse;
import xyz.catuns.imp.api.proposal.dto.BulkProposalRow;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * The proposal tools delegate to the services behind the REST bulk endpoints: the check only
 * reads, and proposing sends every question as a {@code PROPOSE} row (never a direct create).
 */
@ExtendWith(MockitoExtension.class)
class ProposalToolsTest {

    @Mock QuestionProposalService proposalService;
    @Mock BulkProposalService bulkProposalService;

    @InjectMocks ProposalTools proposalTools;

    private final UUID sessionId = UUID.randomUUID();
    private final List<ProposalTools.ProposedQuestion> questions = List.of(
            new ProposalTools.ProposedQuestion("Explain bean scopes.", List.of("spring"), "Asked at Acme", 3),
            new ProposalTools.ProposedQuestion("What is a pod?", null, null, null));

    @Test
    void checkNewQuestions_onlyChecks() {
        BulkCheckResponse expected = new BulkCheckResponse(List.of(), Map.of());
        when(proposalService.checkBulk(any())).thenReturn(expected);

        assertThat(proposalTools.checkNewQuestions(sessionId, questions)).isSameAs(expected);

        verify(proposalService).checkBulk(new BulkCheckRequest(sessionId, List.of(
                new BulkProposalRow("Explain bean scopes.", List.of("spring"), "Asked at Acme"),
                new BulkProposalRow("What is a pod?", null, null))));
        verifyNoMoreInteractions(proposalService);
        verifyNoInteractions(bulkProposalService);
    }

    @Test
    void proposeQuestions_sendsEveryQuestionForReview() {
        BulkApplyResponse expected = BulkApplyResponse.from(List.of());
        when(bulkProposalService.apply(any(), any())).thenReturn(expected);

        assertThat(proposalTools.proposeQuestions(sessionId, questions)).isSameAs(expected);

        verify(bulkProposalService).apply(new BulkApplyRequest(sessionId, List.of(
                new BulkApplyRequest.Row(BulkApplyRequest.Choice.PROPOSE, null, "Explain bean scopes.",
                        List.of("spring"), "Asked at Acme", 3),
                new BulkApplyRequest.Row(BulkApplyRequest.Choice.PROPOSE, null, "What is a pod?", null, null, null))),
                null);
        verifyNoInteractions(proposalService);
    }

    @Test
    void listSessionProposals_onlyReads() {
        when(proposalService.listBySession(sessionId)).thenReturn(List.of());

        assertThat(proposalTools.listSessionProposals(sessionId)).isEmpty();

        verify(proposalService).listBySession(sessionId);
        verifyNoMoreInteractions(proposalService);
        verifyNoInteractions(bulkProposalService);
    }
}
