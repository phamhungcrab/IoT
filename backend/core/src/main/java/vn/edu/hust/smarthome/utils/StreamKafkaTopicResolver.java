package vn.edu.hust.smarthome.utils;

import org.springframework.stereotype.Component;

@Component
public class StreamKafkaTopicResolver {

    private static final String HOME_TOPIC_PREFIX = "/topic/homes/";

    public String resolveHomeTelemetryTopic(String homeId) {
        return HOME_TOPIC_PREFIX + homeId + "/telemetry";
    }

    public String resolveDeviceTelemetryTopic(String homeId, String deviceId) {
        return HOME_TOPIC_PREFIX + homeId + "/devices/" + deviceId + "/telemetry";
    }

    public String resolveHomeLifecycleTopic(String homeId) {
        return HOME_TOPIC_PREFIX + homeId + "/lifecycle";
    }

    public String resolveHomeAlertTopic(String homeId) {
        return HOME_TOPIC_PREFIX + homeId + "/alerts";
    }
}