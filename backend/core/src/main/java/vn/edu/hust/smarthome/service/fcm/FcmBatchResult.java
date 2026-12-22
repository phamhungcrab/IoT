package vn.edu.hust.smarthome.service.fcm;

import java.util.List;

public record FcmBatchResult(
        int successCount,
        List<String> invalidTokens,
        List<String> retryableTokens,
        List<String> permanentFailedTokens
) {
    public static FcmBatchResult empty() {
        return new FcmBatchResult(0, List.of(), List.of(), List.of());
    }
}
