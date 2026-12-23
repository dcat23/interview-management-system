-- Question proposals: new questions wait here for a reviewer before they reach the question bank,
-- which holds no approval state. Plan: the question bank repository's docs/ims-integration.md,
-- "Guarding how questions are added".

-- How a client's name is treated when it appears in a draft. BLOCK stops the submission; WARN,
-- for names that are also common words or technologies ("Oracle", "Target"), lets it through
-- and shows the hit to the reviewer. Admins set it.
ALTER TABLE end_clients
    ADD COLUMN name_match_mode varchar(10) NOT NULL DEFAULT 'BLOCK'
        CHECK (name_match_mode IN ('BLOCK', 'WARN'));

CREATE TABLE question_proposals (
    id                   uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    draft_body           text        NOT NULL,
    draft_tags           text[]      NOT NULL DEFAULT '{}',
    -- Close bank questions found when the draft was submitted, best first.
    matched_question_ids uuid[]      NOT NULL DEFAULT '{}',
    -- Clients in WARN mode whose names the draft contains.
    warned_client_ids    uuid[]      NOT NULL DEFAULT '{}',
    session_id           uuid        NOT NULL REFERENCES interview_sessions (id),
    display_order        int         NOT NULL DEFAULT 0,
    notes                text,
    status               varchar(20) NOT NULL DEFAULT 'PENDING'
                             CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    proposed_by          uuid        NOT NULL REFERENCES users (id),
    reviewed_by          uuid        REFERENCES users (id),
    reviewed_at          timestamptz,
    rejection_reason     text,
    created_question_id  uuid,
    created_at           timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_question_proposals_status  ON question_proposals (status, created_at);
CREATE INDEX idx_question_proposals_session ON question_proposals (session_id);

-- The same draft (trimmed, whitespace collapsed, case ignored) is pending at most once per session.
CREATE UNIQUE INDEX uq_question_proposals_pending_draft
    ON question_proposals (session_id, lower(regexp_replace(btrim(draft_body), '\s+', ' ', 'g')))
    WHERE status = 'PENDING';
