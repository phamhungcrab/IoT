package vn.edu.hust.smarthome;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;
import vn.edu.hust.smarthome.entity.ControlLogEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.entity.enums.ControlStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.SecurityMode;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.ControlLogRepository;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.SecurityAlertRepository;
import vn.edu.hust.smarthome.repository.TelemetryJdbcBatchRepository;
import vn.edu.hust.smarthome.repository.TelemetryRecordRepository;
import vn.edu.hust.smarthome.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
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
    private TelemetryJdbcBatchRepository telemetryJdbcBatchRepository;

    @Autowired
    private ControlLogRepository controlLogRepository;

    @Autowired
    private SecurityAlertRepository securityAlertRepository;

    @Autowired
    private KafkaAdmin kafkaAdmin;

    @Autowired
    private SmarthomeProperties properties;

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
                homeId, owner.getId(), List.of(HomeRole.OWNER, HomeRole.ADMIN)
        ));
        assertFalse(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(
                homeId, member.getId(), List.of(HomeRole.OWNER, HomeRole.ADMIN)
        ));

        DeviceEntity nodeA = deviceRepository.findByTbDeviceName("node-a").orElseThrow();
        DeviceEntity nodeB = deviceRepository.findByTbDeviceName("node-b").orElseThrow();
        assertEquals(DeviceType.ENVIRONMENT, nodeA.getDeviceType());
        assertEquals(DeviceType.SECURITY, nodeB.getDeviceType());

        AutomationConfigEntity config = automationConfigRepository.findByHomeId(homeId).orElseThrow();
        assertEquals(SecurityMode.HOME, config.getSecurityMode());
    }

    @Test
    @Transactional
    void jsonbEntitiesAndJdbcBatchTelemetry_PersistAndAggregateCorrectly() {
        DeviceEntity nodeA = deviceRepository.findById("node-a").orElseThrow();
        DeviceEntity nodeB = deviceRepository.findById("node-b").orElseThrow();
        UserEntity owner = userRepository.findByUsername("owner").orElseThrow();
        HomeEntity home = homeRepository.findById(1L).orElseThrow();

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        telemetryJdbcBatchRepository.upsertLatestState(
                nodeA.getId(),
                "{\"temperature_c\":29.5,\"humidity_pct\":64.0,\"lamp_on\":true}",
                now
        );

        DeviceLatestStateEntity latest = deviceLatestStateRepository.findById(nodeA.getId()).orElseThrow();
        assertEquals(29.5, ((Number) latest.getTelemetryJson().get("temperature_c")).doubleValue(), 0.001);
        assertEquals(Boolean.TRUE, latest.getTelemetryJson().get("lamp_on"));

        telemetryJdbcBatchRepository.batchInsert(List.of(
                new TelemetryJdbcBatchRepository.TelemetryPoint(nodeA.getId(), "temperature_c", 28.0, null, null, now.minusSeconds(120)),
                new TelemetryJdbcBatchRepository.TelemetryPoint(nodeA.getId(), "temperature_c", 30.0, null, null, now.minusSeconds(60)),
                new TelemetryJdbcBatchRepository.TelemetryPoint(nodeA.getId(), "lamp_on", null, true, null, now)
        ));

        var rawRecords = telemetryRecordRepository.findByDeviceIdAndMetricKeyAndTsBetweenOrderByTsAsc(
                nodeA.getId(), "temperature_c", now.minusSeconds(300), now.plusSeconds(10)
        );
        assertEquals(2, rawRecords.size());

        var buckets = telemetryJdbcBatchRepository.queryAggregatedHistory(
                nodeA.getId(), "temperature_c", now.minusSeconds(300), now.plusSeconds(10), 300
        );
        assertFalse(buckets.isEmpty());
        assertEquals(29.0, buckets.get(0).avgValue(), 0.01);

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
