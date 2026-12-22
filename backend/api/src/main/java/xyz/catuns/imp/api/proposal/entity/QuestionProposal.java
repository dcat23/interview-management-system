package xyz.catuns.imp.api.proposal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A new question waiting for a reviewer. Only an approved proposal reaches the question bank,
 * which holds no approval state; the draft is linked to its session once approved.
 */
@Entity
@Table(name = "question_proposals")
@Getter
@Setter
@NoArgsConstructor
public class QuestionProposal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "draft_body", nullable = false)
    private String draftBody;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "draft_tags", nullable = false, columnDefinition = "text[]")
    private List<String> draftTags = new ArrayList<>();

    /** Close questions found when the draft was submitted, best first. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "matched_question_ids", nullable = false, columnDefinition = "uuid[]")
    private List<UUID> matchedQuestionIds = new ArrayList<>();

    /** Clients in {@code WARN} mode whose names the draft contains. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "warned_client_ids", nullable = false, columnDefinition = "uuid[]")
    private List<UUID> warnedClientIds = new ArrayList<>();

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "notes")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ProposalStatus status = ProposalStatus.PENDING;

    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "created_question_id")
    private UUID createdQuestionId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
