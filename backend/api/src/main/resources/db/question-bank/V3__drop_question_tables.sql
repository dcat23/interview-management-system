-- Question bank migration, step 7 (see question-bank docs/ims-integration.md).
-- Move to db/migration in the cleanup release, after the flag is removed and the Question,
-- QuestionVersion entities and repositories are deleted. The bank holds the text; client and
-- round come from the session.
DROP TABLE question_versions;   -- references questions
DROP TABLE questions;           -- also drops questions_search_vector_trigger and the indexes
DROP FUNCTION questions_search_vector_update();
