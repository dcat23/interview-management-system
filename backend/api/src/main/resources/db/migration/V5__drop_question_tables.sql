-- Question bank migration, step 7 (see question-bank docs/ims-integration.md): the cleanup
-- release, with the flag and the Question and QuestionVersion code removed. The bank holds the
-- text; client and round come from the session. session_questions lost its foreign key to
-- questions in V2. Ship only after the import has been verified (H1 to H7) and IMS has run on
-- the bank in production: this drops the old copy for good.
DROP TABLE question_versions;   -- references questions
DROP TABLE questions;           -- also drops questions_search_vector_trigger and the indexes
DROP FUNCTION questions_search_vector_update();
