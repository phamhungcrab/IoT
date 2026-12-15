package vn.edu.hust.smarthome;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.device.RegisterX509DeviceRequest;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RevokedCertificateRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceProvisioningService;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.service.pki.PkiVerificationService;
import vn.edu.hust.smarthome.service.pki.ProvisionNonceStore;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeviceProvisioningServiceUnitTest {

    @Mock
    private HomeRepository homeRepository;
    @Mock
    private RoomRepository roomRepository;
    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private DeviceLatestStateRepository deviceLatestStateRepository;
    @Mock
    private RevokedCertificateRepository revokedCertificateRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PkiVerificationService pkiVerificationService;
    @Mock
    private ProvisionNonceStore provisionNonceStore;
    @Mock
    private ThingsboardGateway thingsboardGateway;
    @Mock
    private TransactionTemplate transactionTemplate;

    @Test
    void registerDeviceX509_RollsBackThingsboardDeviceWhenPostgresPersistFails() throws Exception {
        SmarthomeProperties properties = new SmarthomeProperties();
        DeviceProvisioningService service = new DeviceProvisioningService(
                homeRepository,
                roomRepository,
                deviceRepository,
                deviceLatestStateRepository,
                revokedCertificateRepository,
                userRepository,
                pkiVerificationService,
                provisionNonceStore,
                thingsboardGateway,
                properties,
                transactionTemplate
        );

        var hierarchy = TestPkiFixtures.sharedHierarchy();
        var bundle = hierarchy.issueDeviceG1("node-rollback", "ENV_NODE_V1");
        var verified = new PkiVerificationService.VerifiedDeviceCert(
                "node-rollback",
                "ENV_NODE_V1",
                bundle.certSerialHex(),
                hierarchy.intermediateG1().serialHex(),
                "AABBCC",
                Instant.now().plusSeconds(3600),
                "CN=node-rollback",
                bundle.certificate().getPublicKey()
        );

        UserPrincipal owner = new UserPrincipal(UserEntity.builder()
                .id(2L).username("owner").email("owner@smarthome.local")
                .passwordHash("h").fullName("Owner").systemRole(SystemRole.ROLE_USER)
                .isActive(true).build());
        HomeEntity home = HomeEntity.builder().id(1L).name("Home 1").build();

        when(pkiVerificationService.verifyDeviceCertificateChain(any(), any())).thenReturn(verified);
        when(revokedCertificateRepository.findByCertSerialNumberIn(any())).thenReturn(List.of());
        when(homeRepository.findById(1L)).thenReturn(Optional.of(home));
        when(thingsboardGateway.provisionDevice(any()))
                .thenReturn(new ThingsboardGateway.TbProvisionResult("tb-orphan-123", "node-rollback", "tok-123"));
        when(transactionTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            when(deviceRepository.saveAndFlush(any()))
                    .thenThrow(new DataIntegrityViolationException("Simulated concurrent duplicate"));
            return cb.doInTransaction(mock(TransactionStatus.class));
        });

        RegisterX509DeviceRequest req = RegisterX509DeviceRequest.builder()
                .deviceName("Node Rollback")
                .nonce("nonce-123")
                .deviceCert("cert")
                .signature("sig")
                .build();

        assertThrows(DuplicateResourceException.class, () -> service.registerDeviceX509(owner, 1L, req));
        verify(thingsboardGateway).deleteDeviceSafely("tb-orphan-123");
    }
}
