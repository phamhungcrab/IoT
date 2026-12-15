package vn.edu.hust.smarthome.service.pki;

public interface ProvisionNonceStore {

    String issueNonce(String serialNumber, Long userId, Long homeId);

    void consumeAndVerify(String serialNumber, String providedNonce, Long expectedUserId, Long expectedHomeId);
}
