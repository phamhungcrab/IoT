package vn.edu.hust.smarthome.service.device;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeRequest;
import vn.edu.hust.smarthome.dto.device.ProvisionChallengeResponse;
import vn.edu.hust.smarthome.dto.device.ProvisionedDeviceCredentialsResponse;
import vn.edu.hust.smarthome.dto.device.RegisterX509DeviceRequest;
import vn.edu.hust.smarthome.dto.device.RotateDeviceTokenResponse;
import vn.edu.hust.smarthome.dto.pki.RevokeCertificateRequest;
import vn.edu.hust.smarthome.dto.pki.RevokedCertificateResponse;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.RevokedCertificateEntity;
import vn.edu.hust.smarthome.entity.RoomEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.exception.UnauthorizedException;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RevokedCertificateRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway;
import vn.edu.hust.smarthome.service.pki.PkiVerificationService;
import vn.edu.hust.smarthome.service.pki.ProvisionNonceStore;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeviceProvisioningService {

    private final HomeRepository homeRepository;
    private final RoomRepository roomRepository;
    private final DeviceRepository deviceRepository;
    private final DeviceLatestStateRepository deviceLatestStateRepository;
    private final RevokedCertificateRepository revokedCertificateRepository;
    private final UserRepository userRepository;
    private final PkiVerificationService pkiVerificationService;
    private final ProvisionNonceStore provisionNonceStore;
    private final ThingsboardGateway thingsboardGateway;
    private final SmarthomeProperties properties;
    private final TransactionTemplate transactionTemplate;

    @Transactional(readOnly = true)
    public ProvisionChallengeResponse createChallenge(
            UserPrincipal currentUser,
            Long homeId,
            ProvisionChallengeRequest request
    ) {
        if (!homeRepository.existsById(homeId)) {
            throw new ResourceNotFoundException("Home", "id", homeId);
        }

        String serialNumber = request.getSerialNumber().trim();
        if (deviceRepository.existsBySerialNumber(serialNumber)) {
            throw new DuplicateResourceException("device.error.serial_already_bound", serialNumber);
        }
        if (revokedCertificateRepository.existsByDeviceSerialNumber(serialNumber)) {
            throw new ForbiddenException("pki.error.device_certificate_revoked", serialNumber);
        }

        String nonce = provisionNonceStore.issueNonce(serialNumber, currentUser.getId(), homeId);
        long ttlSeconds = Math.max(30L, properties.getPki().getChallengeTtlSeconds());
        return ProvisionChallengeResponse.builder()
                .nonce(nonce)
                .expiresInSeconds(ttlSeconds)
                .build();
    }

    public ProvisionedDeviceCredentialsResponse registerDeviceX509(
            UserPrincipal currentUser,
            Long homeId,
            RegisterX509DeviceRequest request
    ) {
        // Kiểm tra chứng chỉ X.509 theo chuỗi (Device -> Intermediate -> Root CA)
        PkiVerificationService.VerifiedDeviceCert verified = pkiVerificationService.verifyDeviceCertificateChain(
                request.getDeviceCert(),
                request.getIntermediateCert()
        );

        // Kiểm tra danh sách chứng chỉ thu hồi
        assertNotRevoked(verified);

        // 3. Validate model_code mapping
        SmarthomeProperties.Pki.ModelSpec modelSpec = properties.getPki().getAllowedModels().get(verified.modelCode());
        if (modelSpec == null) {
            throw new BadRequestException("pki.error.unsupported_model_code", verified.modelCode());
        }

        // Kiểm tra nonce chống tấn công phát lại
        provisionNonceStore.consumeAndVerify(
                verified.serialNumber(),
                request.getNonce(),
                currentUser.getId(),
                homeId
        );

        // 5. Verify ECDSA Proof-of-Possession over the nonce
        pkiVerificationService.verifyProofOfPossession(
                verified.publicKey(),
                request.getNonce(),
                request.getSignature()
        );

        // Kiểm tra sự tồn tại của home, user id trước khi tiến hành đăng ký thiết bị lên thingsboard
        HomeEntity home = homeRepository.findById(homeId)
                .orElseThrow(() -> new ResourceNotFoundException("Home", "id", homeId));
        if (request.getRoomId() != null) {
            RoomEntity room = roomRepository.findById(request.getRoomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Room", "id", request.getRoomId()));
            if (!room.getHome().getId().equals(homeId)) {
                throw new BadRequestException("device.error.room_not_in_home", request.getRoomId(), homeId);
            }
        }
        assertDeviceNotAlreadyBound(verified);

        String cleanDeviceName = request.getDeviceName().trim();

        // 7. Provision device on ThingsBoard & obtain ACCESS_TOKEN
        ThingsboardGateway.TbProvisionResult tbResult = thingsboardGateway.provisionDevice(
                new ThingsboardGateway.TbProvisionCommand(
                        verified.serialNumber(),
                        cleanDeviceName,
                        modelSpec.getTbProfileType(),
                        home.getId(),
                        verified.modelCode(),
                        verified.certSerialNumber(),
                        home.getTbCustomerId()
                )
        );

        // 8. Persist device in PostgreSQL inside a short transaction with compensating rollback on TB
        try {
            DeviceEntity saved = transactionTemplate.execute(status -> {
                HomeEntity managedHome = homeRepository.findById(homeId)
                        .orElseThrow(() -> new ResourceNotFoundException("Home", "id", homeId));
                RoomEntity managedRoom = null;
                if (request.getRoomId() != null) {
                    managedRoom = roomRepository.findById(request.getRoomId())
                            .orElseThrow(() -> new ResourceNotFoundException("Room", "id", request.getRoomId()));
                    if (!managedRoom.getHome().getId().equals(homeId)) {
                        throw new BadRequestException("device.error.room_not_in_home", request.getRoomId(), homeId);
                    }
                }
                assertDeviceNotAlreadyBound(verified);

                Instant now = Instant.now();
                DeviceEntity entity = DeviceEntity.builder()
                        .id(UUID.randomUUID().toString())
                        .home(managedHome)
                        .room(managedRoom)
                        .name(cleanDeviceName)
                        .tbDeviceId(tbResult.tbDeviceId())
                        .tbDeviceName(tbResult.tbDeviceName())
                        .serialNumber(verified.serialNumber())
                        .modelCode(verified.modelCode())
                        .certSerialNumber(verified.certSerialNumber())
                        .issuerCertSerial(verified.issuerCertSerial())
                        .certFingerprintSha256(verified.sha256Fingerprint())
                        .certNotAfter(verified.notAfter())
                        .provisionedAt(now)
                        .deviceType(modelSpec.getDeviceType())
                        .connectionStatus(ConnectionStatus.OFFLINE)
                        .clientAttributes(new HashMap<>())
                        .build();

                DeviceEntity flushed = deviceRepository.saveAndFlush(entity);
                deviceLatestStateRepository.save(DeviceLatestStateEntity.builder()
                        .device(flushed)
                        .telemetryJson(new HashMap<>())
                        .build());
                return flushed;
            });

            return ProvisionedDeviceCredentialsResponse.builder()
                    .deviceId(saved.getId())
                    .tbDeviceId(saved.getTbDeviceId())
                    .serialNumber(saved.getSerialNumber())
                    .modelCode(saved.getModelCode())
                    .deviceType(saved.getDeviceType())
                    .mqttHost(properties.getThingsboard().getMqttHost())
                    .mqttPort(properties.getThingsboard().getMqttPort())
                    .mqttScheme(properties.getThingsboard().getMqttScheme())
                    .accessToken(tbResult.accessToken())
                    .build();
        } catch (Exception ex) {
            log.warn("PostgreSQL persistence failed after ThingsBoard creation (tbDeviceId={}); rolling back ThingsBoard device",
                    tbResult.tbDeviceId(), ex);
            thingsboardGateway.deleteDeviceSafely(tbResult.tbDeviceId());
            if (ex instanceof DataIntegrityViolationException) {
                throw new DuplicateResourceException("device.error.serial_already_bound", verified.serialNumber());
            }
            if (ex instanceof IllegalStateException iex) {
                throw new BadRequestException("device.error.thingsboard_return_error", iex.getMessage());
            }
            throw (RuntimeException) ex;
        }
    }

    @Transactional(readOnly = true)
    public RotateDeviceTokenResponse rotateDeviceToken(UserPrincipal currentUser, String deviceId) {
        DeviceEntity device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));

        List<RevokedCertificateEntity> revocations = revokedCertificateRepository.findByCertSerialNumberIn(
                List.of(device.getCertSerialNumber(), device.getIssuerCertSerial())
        );
        if (!revocations.isEmpty()) {
            throw new ForbiddenException("pki.error.device_certificate_revoked", device.getSerialNumber());
        }

        String newToken = thingsboardGateway.rotateAccessToken(device.getTbDeviceId());
        return RotateDeviceTokenResponse.builder()
                .deviceId(device.getId())
                .tbDeviceId(device.getTbDeviceId())
                .mqttHost(properties.getThingsboard().getMqttHost())
                .mqttPort(properties.getThingsboard().getMqttPort())
                .accessToken(newToken)
                .rotatedAt(Instant.now())
                .build();
    }

    @Transactional
    public RevokedCertificateResponse revokeCertificate(UserPrincipal admin, RevokeCertificateRequest request) {
        if (request == null || request.getCertLevel() == null) {
            throw new BadRequestException("pki.error.invalid_request");
        }
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new BadRequestException("pki.error.reason_required");
        }

        String normalizedSerial;
        try {
            normalizedSerial = normalizeCertSerial(request.getCertSerialNumber());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("pki.error.invalid_cert_serial");
        }
        if (normalizedSerial.isBlank()) {
            throw new BadRequestException("pki.error.invalid_cert_serial");
        }

        if (revokedCertificateRepository.existsById(normalizedSerial)) {
            throw new DuplicateResourceException("pki.error.cert_already_revoked", normalizedSerial);
        }

        UserEntity adminRef = userRepository.findById(admin.getId())
                .orElseThrow(() -> new UnauthorizedException(I18nMessages.msg("error.access_denied")));

        List<DeviceEntity> affected = resolveAffectedDevices(request.getCertLevel(), normalizedSerial);

        String cleanDeviceSerial = trimToNull(request.getDeviceSerialNumber());
        if (cleanDeviceSerial == null && request.getCertLevel() == RevokedCertLevel.DEVICE && affected.size() == 1) {
            cleanDeviceSerial = affected.getFirst().getSerialNumber();
        }
        String cleanSubjectDn = trimToNull(request.getSubjectDn());

        RevokedCertificateEntity entity;
        try {
            entity = revokedCertificateRepository.saveAndFlush(
                    RevokedCertificateEntity.builder()
                            .certSerialNumber(normalizedSerial)
                            .certLevel(request.getCertLevel())
                            .deviceSerialNumber(cleanDeviceSerial)
                            .subjectDn(cleanSubjectDn)
                            .reason(request.getReason().trim())
                            .revokedBy(adminRef)
                            .revokedAt(Instant.now())
                            .build()
            );
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("pki.error.cert_already_revoked", normalizedSerial);
        }

        int unboundCount = 0;
        if (Boolean.TRUE.equals(request.getUnbindActiveDevices()) && !affected.isEmpty()) {
            List<String> tbDeviceIdsToCleanup = affected.stream()
                    .map(DeviceEntity::getTbDeviceId)
                    .filter(id -> id != null && !id.isBlank())
                    .toList();

            deviceRepository.deleteAllInBatch(affected);
            unboundCount = affected.size();

            scheduleThingsboardCleanupAfterCommit(tbDeviceIdsToCleanup);
        }

        return toRevocationResponse(entity, unboundCount);
    }

    private List<DeviceEntity> resolveAffectedDevices(RevokedCertLevel level, String normalizedSerial) {
        return switch (level) {
            case INTERMEDIATE_CA -> deviceRepository.findByIssuerCertSerial(normalizedSerial);
            case DEVICE -> deviceRepository.findByCertSerialNumber(normalizedSerial)
                    .map(List::of)
                    .orElseGet(List::of);
        };
    }

    private void scheduleThingsboardCleanupAfterCommit(List<String> tbDeviceIds) {
        if (tbDeviceIds.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    tbDeviceIds.forEach(thingsboardGateway::deleteDeviceSafely);
                }
            });
        } else {
            tbDeviceIds.forEach(thingsboardGateway::deleteDeviceSafely);
        }
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    @Transactional(readOnly = true)
    public PageResponse<RevokedCertificateResponse> listRevocations(Pageable pageable) {
        Page<RevokedCertificateEntity> page = revokedCertificateRepository.findAllByOrderByRevokedAtDesc(pageable);
        List<RevokedCertificateResponse> items = page.getContent().stream()
                .map(entity -> toRevocationResponse(entity, 0))
                .toList();
        return PageResponse.of(items, page);
    }

    @Transactional
    public void unrevokeCertificate(String certSerialNumber) {
        String normalizedSerial = normalizeCertSerial(certSerialNumber);
        RevokedCertificateEntity entity = revokedCertificateRepository.findById(normalizedSerial)
                .orElseThrow(() -> new ResourceNotFoundException("RevokedCertificate", "cert_serial_number", normalizedSerial));
        revokedCertificateRepository.delete(entity);
    }

    private void assertNotRevoked(PkiVerificationService.VerifiedDeviceCert verified) {
        List<RevokedCertificateEntity> revocations = revokedCertificateRepository.findByCertSerialNumberIn(
                List.of(verified.certSerialNumber(), verified.issuerCertSerial())
        );
        if (revocations.isEmpty()) {
            return;
        }
        Map<String, RevokedCertificateEntity> bySerial = new HashMap<>();
        for (RevokedCertificateEntity r : revocations) {
            bySerial.put(r.getCertSerialNumber(), r);
        }
        if (bySerial.containsKey(verified.issuerCertSerial())) {
            throw new ForbiddenException("pki.error.intermediate_ca_revoked", verified.issuerCertSerial());
        }
        if (bySerial.containsKey(verified.certSerialNumber())) {
            throw new ForbiddenException("pki.error.device_certificate_revoked", verified.serialNumber());
        }
    }

    private void assertDeviceNotAlreadyBound(PkiVerificationService.VerifiedDeviceCert verified) {
        if (deviceRepository.existsBySerialNumber(verified.serialNumber())) {
            throw new DuplicateResourceException("device.error.serial_already_bound", verified.serialNumber());
        }
        if (deviceRepository.existsByCertSerialNumber(verified.certSerialNumber())) {
            throw new DuplicateResourceException("device.error.cert_already_bound", verified.certSerialNumber());
        }
        if (deviceRepository.existsByTbDeviceName(verified.serialNumber())) {
            throw new DuplicateResourceException("device.error.tb_device_name_exists", verified.serialNumber());
        }
    }

    private String normalizeCertSerial(String raw) {
        if (raw == null) {
            return "";
        }
        String stripped = raw.trim().replace(":", "").replace(" ", "").toUpperCase(Locale.ROOT);
        while (stripped.length() > 1 && stripped.startsWith("0")) {
            stripped = stripped.substring(1);
        }
        return stripped;
    }

    private RevokedCertificateResponse toRevocationResponse(RevokedCertificateEntity entity, int unboundCount) {
        return RevokedCertificateResponse.builder()
                .certSerialNumber(entity.getCertSerialNumber())
                .certLevel(entity.getCertLevel())
                .deviceSerialNumber(entity.getDeviceSerialNumber())
                .subjectDn(entity.getSubjectDn())
                .reason(entity.getReason())
                .revokedBy(entity.getRevokedBy() != null ? entity.getRevokedBy().getId() : null)
                .revokedAt(entity.getRevokedAt())
                .unboundDeviceCount(unboundCount)
                .build();
    }
}
