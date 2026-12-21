package vn.edu.hust.smarthome.kafka.publisher;

import vn.edu.hust.smarthome.dto.stream.LifecycleStreamMessage;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertStreamMessage;
import vn.edu.hust.smarthome.dto.stream.TelemetryStreamMessage;

public interface StreamBroadcastPublisher {

    void publishTelemetry(TelemetryStreamMessage message);

    void publishLifecycle(LifecycleStreamMessage message);

    void publishAlert(SecurityAlertStreamMessage message);
}
