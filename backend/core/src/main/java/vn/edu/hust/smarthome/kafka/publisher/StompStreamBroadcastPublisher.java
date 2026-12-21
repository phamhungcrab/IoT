package vn.edu.hust.smarthome.kafka.publisher;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.dto.stream.LifecycleStreamMessage;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertStreamMessage;
import vn.edu.hust.smarthome.dto.stream.TelemetryStreamMessage;
import vn.edu.hust.smarthome.utils.StreamKafkaTopicResolver;

@Component
@RequiredArgsConstructor
public class StompStreamBroadcastPublisher implements StreamBroadcastPublisher {

    private final SimpMessagingTemplate messagingTemplate;
    private final StreamKafkaTopicResolver topicResolver;

    @Override
    public void publishTelemetry(TelemetryStreamMessage message) {
        String homeDest = topicResolver.resolveHomeTelemetryTopic(String.valueOf(message.homeId()));
        String deviceDest = topicResolver.resolveDeviceTelemetryTopic(String.valueOf(message.homeId()), message.deviceId());
        messagingTemplate.convertAndSend(homeDest, message);
        messagingTemplate.convertAndSend(deviceDest, message);
    }

    @Override
    public void publishLifecycle(LifecycleStreamMessage message) {
        String homeDest = topicResolver.resolveHomeLifecycleTopic(String.valueOf(message.homeId()));
        messagingTemplate.convertAndSend(homeDest, message);
    }

    @Override
    public void publishAlert(SecurityAlertStreamMessage message) {
        String homeDest = topicResolver.resolveHomeAlertTopic(String.valueOf(message.homeId()));
        messagingTemplate.convertAndSend(homeDest, message);
    }
}
