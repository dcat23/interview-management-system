-- Question bank migration, step 6 (see question-bank docs/ims-integration.md).
-- Move to db/migration in the release that switches the question module to the bank behind its flag:
-- from then on, new questions exist only in the bank, so session_questions.question_id holds bank IDs
-- that have no row in questions.
-- Run remap-session-questions.sql (from tools/ims-import) before this ships.
ALTER TABLE session_questions DROP CONSTRAINT session_questions_question_id_fkey;
