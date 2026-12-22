package xyz.catuns.imp.api.questionbank;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

/**
 * Consumes the question bank's events while {@code ims.question-bank.enabled} is on.
 * <p>
 * Only the message key is read: the bank keys every event by {@code questionId}
 * (kafka-event-schema.md), and the events are hints to re-read from the bank. So the values,
 * Avro in Confluent's wire format, are taken as bytes and never decoded, and IMS needs neither
 * Avro nor the Schema Registry. The connection settings are IMS's own ({@code spring.kafka.*}).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "ims.question-bank", name = "enabled", havingValue = "true")
public class QuestionBankEventsConfig {

    public static final String CONTAINER_FACTORY = "questionBankEventsContainerFactory";

    @Bean(CONTAINER_FACTORY)
    ConcurrentKafkaListenerContainerFactory<String, byte[]> questionBankEventsContainerFactory(
            ConsumerFactory<?, ?> bootConsumerFactory,
            @Value("${ims.question-bank.events.group-id:ims-question-cache}") String groupId,
            @Value("${ims.question-bank.events.auto-offset-reset:earliest}") String autoOffsetReset) {
        // Boot's factory holds the connection settings, its connection details included.
        Map<String, Object> config = new HashMap<>(bootConsumerFactory.getConfigurationProperties());
        config.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, autoOffsetReset);
        // Topics the bank creates after IMS has subscribed are found within 30 seconds, not 5 minutes.
        config.put(ConsumerConfig.METADATA_MAX_AGE_CONFIG, 30_000);
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);

        ConcurrentKafkaListenerContainerFactory<String, byte[]> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(new DefaultKafkaConsumerFactory<>(config));
        // A failed eviction is retried twice, then skipped: the cached set still expires on its own.
        factory.setCommonErrorHandler(new DefaultErrorHandler(new FixedBackOff(1000L, 2)));
        return factory;
    }
}
