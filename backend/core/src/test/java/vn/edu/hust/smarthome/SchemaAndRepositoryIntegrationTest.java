package vn.edu.hust.smarthome;

import jakarta.persistence.EntityManager;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;
import vn.edu.hust.smarthome.entity.ControlLogEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.RevokedCertificateEntity;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.TelemetryRecordEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.ControlStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;
import vn.edu.hust.smarthome.entity.enums.SecurityMode;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.ControlLogRepository;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RevokedCertificateRepository;
import vn.edu.hust.smarthome.repository.SecurityAlertRepository;
import vn.edu.hust.smarthome.repository.TelemetryRecordRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestPkiFixtures.TestIntegrationConfig.class)
class SchemaAndRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HomeRepository homeRepository;

    @Autowired
    private HomeMemberRepository homeMemberRepository;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private DeviceLatestStateRepository deviceLatestStateRepository;

    @Autowired
    private AutomationConfigRepository automationConfigRepository;

    @Autowired
    private TelemetryRecordRepository telemetryRecordRepository;

    @Autowired
    private ControlLogRepository controlLogRepository;

    @Autowired
    private SecurityAlertRepository securityAlertRepository;

    @Autowired
    private RevokedCertificateRepository revokedCertificateRepository;

    @Autowired
    private KafkaAdmin kafkaAdmin;

    @Autowired
    private SmarthomeProperties properties;

    @Autowired
    private EntityManager entityManager;

    @Test
    void flywaySeedDataAndHibernateSchemaValidation_Succeed() {
        UserEntity admin = userRepository.findByUsername("admin").orElseThrow();
        UserEntity owner = userRepository.findByUsername("owner").orElseThrow();
        UserEntity member = userRepository.findByUsername("member").orElseThrow();

        assertEquals(SystemRole.ROLE_ADMIN, admin.getSystemRole());
        assertEquals(SystemRole.ROLE_USER, owner.getSystemRole());
        assertEquals(SystemRole.ROLE_USER, member.getSystemRole());

        List<HomeEntity> ownerHomes = homeRepository.findAllByMemberUserId(owner.getId());
        assertFalse(ownerHomes.isEmpty());
        Long homeId = ownerHomes.get(0).getId();

        assertTrue(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(
                homeId, owner.getId(), List.of(HomeRole.ADMIN)
        ));
        assertFalse(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(
                homeId, member.getId(), List.of(HomeRole.ADMIN)
        ));

        // Zero pre-seeded devices on fresh boot (devices must undergo X.509 provisioning)
        assertTrue(deviceRepository.findByTbDeviceName("node-a").isEmpty());
        assertTrue(deviceRepository.findByTbDeviceName("node-b").isEmpty());

        AutomationConfigEntity config = automationConfigRepository.findByHomeId(homeId).orElseThrow();
        assertEquals(SecurityMode.HOME, config.getSecurityMode());
    }

    @Test
    @Transactional
    void jsonbEntitiesAndJdbcBatchTelemetry_PersistAndAggregateCorrectly() {
        UserEntity owner = userRepository.findByUsername("owner").orElseThrow();
        HomeEntity home = homeRepository.findById(1L).orElseThrow();

        DeviceEntity nodeA = deviceRepository.saveAndFlush(DeviceEntity.builder()
                .id("schema-node-a")
                .home(home)
                .name("Schema Node A")
                .tbDeviceId("00000000-0000-0000-0000-00000000010a")
                .tbDeviceName("schema-node-a")
                .serialNumber("schema-node-a")
                .modelCode("ENV_NODE_V1")
                .certSerialNumber("AA01")
                .issuerCertSerial("CA01")
                .certFingerprintSha256("0".repeat(64))
                .certNotAfter(Instant.now().plus(365, ChronoUnit.DAYS))
                .deviceType(DeviceType.ENVIRONMENT)
                .connectionStatus(ConnectionStatus.OFFLINE)
                .clientAttributes(new HashMap<>())
                .build());
        deviceLatestStateRepository.saveAndFlush(DeviceLatestStateEntity.builder()
                .device(nodeA)
                .telemetryJson(new HashMap<>())
                .build());

        DeviceEntity nodeB = deviceRepository.saveAndFlush(DeviceEntity.builder()
                .id("schema-node-b")
                .home(home)
                .name("Schema Node B")
                .tbDeviceId("00000000-0000-0000-0000-00000000010b")
                .tbDeviceName("schema-node-b")
                .serialNumber("schema-node-b")
                .modelCode("SEC_NODE_V1")
                .certSerialNumber("AA02")
                .issuerCertSerial("CA01")
                .certFingerprintSha256("1".repeat(64))
                .certNotAfter(Instant.now().plus(365, ChronoUnit.DAYS))
                .deviceType(DeviceType.SECURITY)
                .connectionStatus(ConnectionStatus.OFFLINE)
                .clientAttributes(new HashMap<>())
                .build());
        deviceLatestStateRepository.saveAndFlush(DeviceLatestStateEntity.builder()
                .device(nodeB)
                .telemetryJson(new HashMap<>())
                .build());

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        deviceLatestStateRepository.upsertLatestState(
                nodeA.getId(),
                "{\"temperature_c\":29.5,\"humidity_pct\":64.0,\"lamp_on\":true}",
                now,
                now
        );
        entityManager.clear();

        DeviceLatestStateEntity latest = deviceLatestStateRepository.findById(nodeA.getId()).orElseThrow();
        assertEquals(29.5, ((Number) latest.getTelemetryJson().get("temperature_c")).doubleValue(), 0.001);
        assertEquals(Boolean.TRUE, latest.getTelemetryJson().get("lamp_on"));

        telemetryRecordRepository.saveAllAndFlush(List.of(
                TelemetryRecordEntity.builder()
                        .device(nodeA)
                        .metricKey("temperature_c")
                        .valueNum(28.0)
                        .ts(now.minusSeconds(120))
                        .build(),
                TelemetryRecordEntity.builder()
                        .device(nodeA)
                        .metricKey("temperature_c")
                        .valueNum(30.0)
                        .ts(now.minusSeconds(60))
                        .build(),
                TelemetryRecordEntity.builder()
                        .device(nodeA)
                        .metricKey("lamp_on")
                        .valueBool(true)
                        .ts(now)
                        .build()
        ));

        var rawRecords = telemetryRecordRepository.findByDeviceIdAndMetricKeyAndTsBetweenOrderByTsAsc(
                nodeA.getId(), "temperature_c", now.minusSeconds(300), now.plusSeconds(10)
        );
        assertEquals(2, rawRecords.size());

        var buckets = telemetryRecordRepository.queryAggregatedHistory(
                nodeA.getId(), "temperature_c", now.minusSeconds(300), now.plusSeconds(10), 300
        );
        assertFalse(buckets.isEmpty());
        assertEquals(29.0, buckets.get(0).getAvgValue(), 0.01);

        ControlLogEntity log = controlLogRepository.saveAndFlush(ControlLogEntity.builder()
                .device(nodeA)
                .user(owner)
                .rpcMethod("setLamp")
                .requestParams(Map.of("enabled", true))
                .responsePayload(Map.of("success", true, "lamp_on", true))
                .status(ControlStatus.APPLIED)
                .latencyMs(142)
                .build());
        assertNotNull(log.getId());

        SecurityAlertEntity alert = securityAlertRepository.saveAndFlush(SecurityAlertEntity.builder()
                .home(home)
                .device(nodeB)
                .alertType(AlertType.INTRUSION_MOTION)
                .severity(AlertSeverity.CRITICAL)
                .message("Phát hiện chuyển động khi nhà đang ở chế độ AWAY")
                .rawContext(Map.of("security_mode", "AWAY", "motion_detected", true))
                .build());
        assertNotNull(alert.getId());
        assertFalse(alert.getAcknowledged());

        RevokedCertificateEntity revoked = revokedCertificateRepository.saveAndFlush(RevokedCertificateEntity.builder()
                .certSerialNumber("DEADBEAF01")
                .certLevel(RevokedCertLevel.INTERMEDIATE_CA)
                .reason("Schema test revocation")
                .build());
        assertTrue(revokedCertificateRepository.existsById(revoked.getCertSerialNumber()));
    }

    @Test
    void internalKafkaTopics_AreProvisionedAndReachable() throws Exception {
        Map<String, Object> adminProps = kafkaAdmin.getConfigurationProperties();
        assertNotNull(adminProps.get(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG));

        try (AdminClient client = AdminClient.create(adminProps)) {
            Set<String> topics = client.listTopics().names().get(10, TimeUnit.SECONDS);
            String telemetryTopic = properties.getKafka().getTopics().getTbTelemetry();
            String lifecycleTopic = properties.getKafka().getTopics().getTbLifecycle();
            String alertsTopic = properties.getKafka().getTopics().getSecurityAlerts();

            assertTrue(topics.contains(telemetryTopic), "Missing topic: " + telemetryTopic);
            assertTrue(topics.contains(lifecycleTopic), "Missing topic: " + lifecycleTopic);
            assertTrue(topics.contains(alertsTopic), "Missing topic: " + alertsTopic);
            assertTrue(topics.contains(telemetryTopic + ".DLT"), "Missing DLT topic");
            assertTrue(topics.contains(lifecycleTopic + ".DLT"), "Missing DLT topic");
        }
    }
}
