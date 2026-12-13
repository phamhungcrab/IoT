package vn.edu.hust.smarthome.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "smarthome")
public class SmarthomeProperties {

    private Kafka kafka = new Kafka();
    private Thingsboard thingsboard = new Thingsboard();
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
        private String username = "";
        private String password = "";
        private String webhookSecret = "";
        private int rpcTimeoutMs = 1800;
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
