package vn.edu.hust.smarthome.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "smarthome.fcm", name = "enabled", havingValue = "true")
public class FirebaseConfig {

    private final SmarthomeProperties properties;

    @Bean
    public FirebaseApp firebaseApp(ResourceLoader resourceLoader) {
        for (FirebaseApp existing : FirebaseApp.getApps()) {
            if (FirebaseApp.DEFAULT_APP_NAME.equals(existing.getName())) {
                log.info("Reusing existing FirebaseApp instance '{}'", existing.getName());
                return existing;
            }
        }

        GoogleCredentials credentials = loadCredentials(properties.getFcm(), resourceLoader);
        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(credentials)
                .build();
        FirebaseApp app = FirebaseApp.initializeApp(options);
        log.info("Initialized FirebaseApp '{}' for FCM push notifications", app.getName());
        return app;
    }

    @Bean
    public FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }

    private GoogleCredentials loadCredentials(SmarthomeProperties.Fcm fcmConfig, ResourceLoader resourceLoader) {
        String credentialsPath = fcmConfig.getCredentialsPath();
        String trimmedPath = credentialsPath.trim();
        try (InputStream is = openPathStream(trimmedPath, resourceLoader)) {
            log.info("Loading Firebase credentials from configured path: {}", trimmedPath);
            return GoogleCredentials.fromStream(is);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Failed to load Firebase credentials from smarthome.fcm.credentials-path=" + trimmedPath, ex);
        }
    }

    private InputStream openPathStream(String path, ResourceLoader resourceLoader) throws IOException {
        if (path.startsWith("classpath:") || path.startsWith("file:")) {
            return resourceLoader.getResource(path).getInputStream();
        }
        return Files.newInputStream(Path.of(path));
    }
}
