package vn.edu.hust.smarthome.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.thingsboard.client.ThingsboardClient;

@Configuration
@Slf4j
public class ThingsboardConfig {

    @Value("${smarthome.thingsboard.base-url}")
    private String tbUrl;

    @Value("${smarthome.thingsboard.api-key}")
    private String tbApiKey;

    @Bean
    public ThingsboardClient tbClient() {
        return ThingsboardClient.builder()
                .url(tbUrl)
                .apiKey(tbApiKey)
                .maxRetries(5)
                .initialRetryDelayMs(1000)
                .maxRetryDelayMs(30_000)
                .build();
    }
}
