package vn.edu.hust.smarthome.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "smarthome")
public class SmarthomeProperties {

    private Kafka kafka = new Kafka();
    private Thingsboard thingsboard = new Thingsboard();
    private Pki pki = new Pki();
    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();

    @Getter
    @Setter
    public static class Kafka {
        private Topics topics = new Topics();

        @Getter
        @Setter
        public static class Topics {
            private String tbTelemetry = "smarthome.tb.telemetry";
            private String tbLifecycle = "smarthome.tb.lifecycle";
            private String securityAlerts = "smarthome.security.alerts";
        }
    }

    @Getter
    @Setter
    public static class Thingsboard {
        private String baseUrl = "https://thingsboard.cloud";
        private String apiKey = "";
        private String username = "";
        private String password = "";
        private String webhookSecret = "";
        private String mqttHost = "mqtt.thingsboard.cloud";
        private int mqttPort = 1883;
        private int rpcTimeoutMs = 1800;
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
            map.put("SMART_SWITCH_1CH", new ModelSpec(DeviceType.OTHER, "SMART_SWITCH_1CH"));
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
        private long accessExpirationMs = 900_000L;
        private long refreshExpirationMs = 604_800_000L;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000");
    }
}
