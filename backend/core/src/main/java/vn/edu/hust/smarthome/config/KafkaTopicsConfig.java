package vn.edu.hust.smarthome.config;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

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

    @Bean
    public NewTopic securityAlertsDltTopic() {
        return TopicBuilder.name(properties.getKafka().getTopics().getSecurityAlerts() + ".DLT")
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public CommonErrorHandler kafkaCommonErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
    }
}
