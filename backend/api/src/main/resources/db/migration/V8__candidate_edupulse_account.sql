-- The EduPulse (Auth0) account of a candidate, linked by staff. Candidates never sign in to IMS with it: it only
-- finds the candidate behind an EduPulse token on GET /edupulse/prep (docs/security.md, "EduPulse prep").
ALTER TABLE users ADD COLUMN idp_issuer  varchar(255);
ALTER TABLE users ADD COLUMN idp_subject varchar(255);
ALTER TABLE users ADD CONSTRAINT uc_users_idp UNIQUE (idp_issuer, idp_subject);
ALTER TABLE users ADD CONSTRAINT ck_users_idp CHECK ((idp_issuer IS NULL) = (idp_subject IS NULL));
