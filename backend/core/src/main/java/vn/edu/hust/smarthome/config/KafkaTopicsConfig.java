package vn.edu.hust.smarthome.config;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@RequiredArgsConstructor
public class KafkaTopicsConfig {

    private final SmarthomeProperties properties;

    @Bean
    public NewTopic tbTelemetryTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getTbTelemetry())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic tbLifecycleTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getTbLifecycle())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic securityAlertsTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getSecurityAlerts())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic tbTelemetryDltTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getTbTelemetry() + ".DLT")
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic tbLifecycleDltTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getTbLifecycle() + ".DLT")
                .partitions(1)
                .replicas(1)
                .build();
    }
}
