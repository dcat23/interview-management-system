-- A user can hold several roles (for example SUPPORTER and REVIEWER); the web app shows one role's
-- pages at a time. REVIEWER approves question proposals (question bank docs/ims-integration.md).
ALTER TYPE user_role ADD VALUE IF NOT EXISTS 'reviewer';

CREATE TABLE user_roles (
    user_id uuid      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    user_role NOT NULL,
    PRIMARY KEY (user_id, role)
);
CREATE INDEX idx_user_roles_role ON user_roles (role);

INSERT INTO user_roles (user_id, role) SELECT id, role FROM users;

DROP INDEX idx_users_role;
ALTER TABLE users DROP COLUMN role;
