package xyz.catuns.imp.api.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.*} settings. Kafka topics are read with {@code @Value} (see KafkaConfig); base 2.0
 * dropped the shared Feign, OpenAPI and topic property classes this used to nest.
 */
@ConfigurationProperties(prefix = "app")
@Data
public class AppProperties {

    private OpenApi openApi = new OpenApi();

    @Data
    public static class OpenApi {
        private String title;
        private String version;
        private String description;
        private String url;
        private String email;
    }
}
