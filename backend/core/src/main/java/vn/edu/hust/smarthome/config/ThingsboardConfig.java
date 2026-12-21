package vn.edu.hust.smarthome.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.thingsboard.client.ApiClient;
import org.thingsboard.client.api.ThingsboardApi;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@Slf4j
public class ThingsboardConfig {

    @Value("${smarthome.thingsboard.base-url}")
    private String tbUrl;

    @Value("${smarthome.thingsboard.api-key}")
    private String tbApiKey;

    @Bean
    public ThingsboardApi tbClient(SmarthomeProperties properties) {
        SmarthomeProperties.Thingsboard tb = properties.getThingsboard();
        int connectMs = Math.max(500, tb.getConnectTimeoutMs());
        int effectiveReadMs = Math.max(
                Math.max(1000, tb.getReadTimeoutMs()),
                tb.getRpcTimeoutMs() + Math.max(200, tb.getRpcTimeoutBufferMs())
        );

        ApiClient apiClient = new ApiClient();
        apiClient.updateBaseUri(tbUrl);
        apiClient.setConnectTimeout(Duration.ofMillis(connectMs));
        apiClient.setReadTimeout(Duration.ofMillis(effectiveReadMs));
        apiClient.setRequestInterceptor(req -> {
            if (tbApiKey != null && !tbApiKey.isBlank()) {
                req.header("Authorization", "ApiKey " + tbApiKey);
            }
        });

        log.info("Configured ThingsboardApi client (connectTimeoutMs={}, readTimeoutMs={})",
                connectMs, effectiveReadMs);
        return new ThingsboardApi(apiClient);
    }

    @Bean("thingsboardRestClient")
    public RestClient thingsboardRestClient(SmarthomeProperties properties) {
        SmarthomeProperties.Thingsboard tb = properties.getThingsboard();
        int connectMs = tb.getConnectTimeoutMs();
        int effectiveReadMs = tb.getReadTimeoutMs();

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectMs))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(effectiveReadMs));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(tbUrl)
                .requestFactory(requestFactory);

        if (tbApiKey != null && !tbApiKey.isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "ApiKey " + tbApiKey);
        }

        return builder.build();
    }
}
