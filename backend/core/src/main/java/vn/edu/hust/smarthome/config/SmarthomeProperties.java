package vn.edu.hust.smarthome.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
@ConfigurationProperties(prefix = "smarthome")
public class SmarthomeProperties {

    private Kafka kafka = new Kafka();
    private WebSocket websocket = new WebSocket();
    private Fcm fcm = new Fcm();
    private Telemetry telemetry = new Telemetry();
    private Ota ota = new Ota();
    private Thingsboard thingsboard = new Thingsboard();
    private Pki pki = new Pki();
    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();

    @Getter
    @Setter
    public static class Kafka {
        private Topics topics = new Topics();
        private Consumer consumer = new Consumer();

        @Getter
        @Setter
        public static class Topics {
            private String tbTelemetry = "smarthome.tb.telemetry";
            private String tbLifecycle = "smarthome.tb.lifecycle";
            private String securityAlerts = "smarthome.security.alerts";
        }

        @Getter
        @Setter
        public static class Consumer {
            private String wsBroadcasterGroupId = "smarthome-ws-broadcaster";
            private String stateUpdaterGroupId = "smarthome-state-updater";
            private String fcmNotifierGroupId = "smarthome-fcm-notifier";
        }
    }

    @Getter
    @Setter
    public static class WebSocket {
        private String endpoint = "/smarthome/ws";
        private String sockjsEndpoint = "/smarthome/ws-sockjs";
        private long heartbeatMs = 10_000L;
        private long maxLiveEventAgeMs = 60_000L;
    }

    @Getter
    @Setter
    public static class Fcm {
        private boolean enabled = false;
        private String credentialsPath = "";
        private String credentialsBase64 = "";
        private long maxEventAgeMs = 300_000L;
        private long dedupWindowSeconds;
        private int ttlSeconds = 300;
        private int multicastBatchSize;
        private int transientMaxRetries = 2;
        private long transientRetryBackoffMs = 500L;
        private int inactiveRetentionDays = 90;
        private String androidChannelCritical = "smarthome_security_critical";
        private String androidChannelDefault = "smarthome_security_alerts";
        private Set<AlertSeverity> enabledSeverities = EnumSet.of(AlertSeverity.CRITICAL, AlertSeverity.WARNING);
    }

    @Getter
    @Setter
    public static class Telemetry {
        private long historyCacheTtlSeconds = 15L;
        private int historyMaxLimit = 1000;
        private long attributesCacheTtlSeconds = 30L;
    }

    @Getter
    @Setter
    public static class Ota {
        private long maxFirmwareSizeBytes = 4_194_304L;
        private long maxManifestSizeBytes = 262_144L;
    }

    @Getter
    @Setter
    public static class Thingsboard {
        private String baseUrl;
        private String apiKey = "";
        private String username = "";
        private String password = "";
        private String mqttHost;
        private int mqttPort;
        private String mqttScheme;
        private int rpcTimeoutMs;
        private int connectTimeoutMs;
        private int readTimeoutMs;
        private int callTimeoutMs;
        private int rpcTimeoutBufferMs;
    }

    @Getter
    @Setter
    public static class Pki {
        private String rootCaCertPath = "";
        private List<String> trustedIntermediateCertPaths = new ArrayList<>();
        private long challengeTtlSeconds = 180L;
        private Map<String, ModelSpec> allowedModels = defaultModels();

        private static Map<String, ModelSpec> defaultModels() {
            Map<String, ModelSpec> map = new LinkedHashMap<>();
            map.put("ENV_NODE_V1", new ModelSpec(DeviceType.ENVIRONMENT, "ENV_NODE_V1"));
            map.put("SEC_NODE_V1", new ModelSpec(DeviceType.SECURITY, "SEC_NODE_V1"));
            map.put("SMART_SWITCH_1CH", new ModelSpec(DeviceType.SWITCH, "SMART_SWITCH_1CH"));
            map.put("TEST", new ModelSpec(DeviceType.TEST, "TEST"));
            return map;
        }

        @Getter
        @Setter
        @NoArgsConstructor
        @AllArgsConstructor
        public static class ModelSpec {
            private DeviceType deviceType = DeviceType.OTHER;
            private String tbProfileType = "DEFAULT";
        }
    }

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long accessExpirationMs;
        private long refreshExpirationMs;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000");
    }
}
