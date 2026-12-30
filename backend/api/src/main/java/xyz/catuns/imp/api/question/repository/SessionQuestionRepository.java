package xyz.catuns.imp.api.question.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import xyz.catuns.imp.api.question.entity.SessionQuestion;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionQuestionRepository extends JpaRepository<SessionQuestion, UUID> {
    List<SessionQuestion> findBySessionIdOrderByDisplayOrder(UUID sessionId);
    List<SessionQuestion> findBySessionIdIn(Collection<UUID> sessionIds);
    Optional<SessionQuestion> findBySessionIdAndQuestionId(UUID sessionId, UUID questionId);
    boolean existsBySessionIdAndQuestionId(UUID sessionId, UUID questionId);

    @Query("select distinct sq.sessionId from SessionQuestion sq where sq.questionId = :questionId")
    List<UUID> findSessionIdsByQuestionId(@Param("questionId") UUID questionId);

    /** Where each question was asked: client and round come from the session, not the question. */
    @Query("""
            select distinct new xyz.catuns.imp.api.question.repository.QuestionUse(sq.questionId, p.clientId, s.round)
            from SessionQuestion sq
            join InterviewSession s on s.id = sq.sessionId
            join InterviewProcess p on p.id = s.processId
            """)
    List<QuestionUse> findQuestionUses();

    @Query("""
            select distinct new xyz.catuns.imp.api.question.repository.QuestionUse(sq.questionId, p.clientId, s.round)
            from SessionQuestion sq
            join InterviewSession s on s.id = sq.sessionId
            join InterviewProcess p on p.id = s.processId
            where p.clientId = :clientId
            """)
    List<QuestionUse> findQuestionUsesByClient(@Param("clientId") UUID clientId);
}
