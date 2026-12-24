-- Sign-in for /oauth2/authorize moves to the web app (docs/security.md, "MCP over OAuth").
-- The web app, holding the user's IMS token, asks for a handoff code; the browser brings it back
-- to /oauth2/handoff, which signs the user in to IMS's OAuth session.
--
-- A code is single-use and short-lived, and stored only as its SHA-256 hash. It is bound to the
-- request ID the IMS session sent the browser out with, so it signs in that session only: a code
-- minted for one browser cannot sign in another (no session swap).
CREATE TABLE oauth_handoffs (
    code_hash  varchar(64)  NOT NULL,
    request_id varchar(100) NOT NULL,
    user_id    uuid         NOT NULL,
    expires_at timestamptz  NOT NULL,
    CONSTRAINT pk_oauth_handoffs PRIMARY KEY (code_hash),
    CONSTRAINT fk_oauth_handoffs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_oauth_handoffs_expires_at ON oauth_handoffs (expires_at);
