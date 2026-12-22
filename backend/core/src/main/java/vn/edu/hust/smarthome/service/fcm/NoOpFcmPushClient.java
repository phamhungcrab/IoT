package vn.edu.hust.smarthome.service.fcm;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@ConditionalOnMissingBean(FcmPushClient.class)
public class NoOpFcmPushClient implements FcmPushClient {

    @Override
    public FcmBatchResult sendMulticast(FcmAlertPayload payload, List<String> tokens) {
        log.debug("FCM disabled — skipping push for homeId={} alertType={} targetCount={}",
                payload.homeId(), payload.alertType(), tokens != null ? tokens.size() : 0);
        return FcmBatchResult.empty();
    }
}
