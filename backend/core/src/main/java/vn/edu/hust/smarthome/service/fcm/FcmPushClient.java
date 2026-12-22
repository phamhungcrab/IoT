package vn.edu.hust.smarthome.service.fcm;

import java.util.List;

public interface FcmPushClient {

    FcmBatchResult sendMulticast(FcmAlertPayload payload, List<String> tokens);
}
