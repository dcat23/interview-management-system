package xyz.catuns.imp.api.proposal.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import xyz.catuns.imp.api.proposal.entity.ProposalStatus;
import xyz.catuns.imp.api.proposal.entity.QuestionProposal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionProposalRepository extends JpaRepository<QuestionProposal, UUID> {

    /** Held until the review commits, so two reviewers cannot both post the same proposal. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM QuestionProposal p WHERE p.id = :id")
    Optional<QuestionProposal> findByIdForUpdate(@Param("id") UUID id);

    Page<QuestionProposal> findByStatus(ProposalStatus status, Pageable pageable);

    List<QuestionProposal> findBySessionIdOrderByCreatedAtDesc(UUID sessionId);

    /** The pending proposal with the same draft in the session, compared as uq_question_proposals_pending_draft does. */
    @Query(value = "SELECT * FROM question_proposals WHERE session_id = :sessionId AND status = 'PENDING' " +
            "AND lower(regexp_replace(btrim(draft_body), '\\s+', ' ', 'g')) " +
            "  = lower(regexp_replace(btrim(:body), '\\s+', ' ', 'g'))",
            nativeQuery = true)
    Optional<QuestionProposal> findPendingDraft(@Param("sessionId") UUID sessionId, @Param("body") String body);
}
