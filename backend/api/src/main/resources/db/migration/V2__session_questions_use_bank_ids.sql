-- Question bank migration, step 6 (see question-bank docs/ims-integration.md).
-- Ships with the question module's switch to the bank (ims.question-bank.enabled): with the flag on,
-- new questions exist only in the bank, so session_questions.question_id holds bank IDs that have no
-- row in questions. With the flag off, SessionQuestionService still checks that the question exists.
-- Run remap-session-questions.sql (from tools/ims-import) before turning the flag on.
ALTER TABLE session_questions DROP CONSTRAINT session_questions_question_id_fkey;
