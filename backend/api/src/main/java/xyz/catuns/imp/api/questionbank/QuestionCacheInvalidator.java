package xyz.catuns.imp.api.questionbank;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.config.CacheConfig;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;

import java.util.List;
import java.util.UUID;

/**
 * Clears the cached question lists of every session that uses a question, when the bank says the
 * question changed. {@code created} is included because an import keeps IMS's question IDs, so
 * sessions can link a question before the bank has it. The next read re-reads the bank, so the
 * order of events across topics does not matter.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ims.question-bank", name = "enabled", havingValue = "true")
public class QuestionCacheInvalidator {

    public static final String CREATED = "edu.question.created.v1";
    public static final String VERSION_CREATED = "edu.question.version-created.v1";
    public static final String TAGS_CHANGED = "edu.question.tags-changed.v1";
    public static final String RETIRED = "edu.question.retired.v1";

    private final SessionQuestionRepository sessionQuestionRepository;
    private final CacheManager cacheManager;

    @KafkaListener(id = "question-bank-events", idIsGroup = false,
            topics = {CREATED, VERSION_CREATED, TAGS_CHANGED, RETIRED},
            containerFactory = QuestionBankEventsConfig.CONTAINER_FACTORY)
    public void onEvent(ConsumerRecord<String, byte[]> event) {
        UUID questionId;
        try {
            questionId = UUID.fromString(event.key());
        } catch (IllegalArgumentException | NullPointerException e) {
            log.warn("Skipping {} event at offset {}: key {} is not a question ID",
                    event.topic(), event.offset(), event.key());
            return;
        }
        List<UUID> sessionIds = sessionQuestionRepository.findSessionIdsByQuestionId(questionId);
        Cache cache = cacheManager.getCache(CacheConfig.QUESTIONS_BY_SESSION);
        if (cache == null || sessionIds.isEmpty()) {
            return;
        }
        sessionIds.forEach(cache::evict);
        log.debug("{} for question {} cleared {} cached session lists", event.topic(), questionId, sessionIds.size());
    }
}
