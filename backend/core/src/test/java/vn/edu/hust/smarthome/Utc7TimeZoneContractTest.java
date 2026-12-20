package vn.edu.hust.smarthome;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.converter.DefaultContentTypeResolver;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.util.MimeTypeUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.response.ApiResponse;
import vn.edu.hust.smarthome.config.JacksonTimeZoneConfig;
import vn.edu.hust.smarthome.config.WebTimeZoneConfig;
import vn.edu.hust.smarthome.dto.stream.TelemetryStreamMessage;
import vn.edu.hust.smarthome.dto.telemetry.TelemetryPointResponse;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;

class Utc7TimeZoneContractTest {

    private final JsonMapper utc7Mapper = createUtc7Mapper();
    private final WebTimeZoneConfig.StringToInstantConverter queryConverter =
            new WebTimeZoneConfig.StringToInstantConverter();

    private static JsonMapper createUtc7Mapper() {
        JsonMapper.Builder builder = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        new JacksonTimeZoneConfig().utc7JacksonCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    void instantSerialization_FormatsWithUtc7Offset() {
        Instant sample = Instant.parse("2026-12-20T09:53:51.123Z");
        String expected = "2026-12-20T16:53:51.123+07:00";

        ApiResponse<TelemetryPointResponse> apiResponse = ApiResponse.<TelemetryPointResponse>builder()
                .success(true)
                .code(200)
                .data(new TelemetryPointResponse(sample, 28.5))
                .timestamp(sample)
                .build();

        JsonNode apiTree = utc7Mapper.readTree(utc7Mapper.writeValueAsString(apiResponse));
        assertEquals(expected, apiTree.get("timestamp").asString());
        assertEquals(expected, apiTree.get("data").get("ts").asString());

        TelemetryStreamMessage streamMessage = new TelemetryStreamMessage(
                TelemetryStreamMessage.EVENT_TYPE,
                10L,
                2L,
                "dev-1",
                "tb-1",
                sample,
                Map.of("temperature_c", 28.5)
        );
        JsonNode streamTree = utc7Mapper.readTree(utc7Mapper.writeValueAsString(streamMessage));
        assertEquals(expected, streamTree.get("ts").asString());
        assertEquals("dev-1", streamTree.get("device_id").asString());
    }

    @Test
    void instantDeserialization_AcceptsOffsetUtcLocalAndEpochMillis() {
        Instant expectedWithMillis = Instant.parse("2026-12-20T09:53:51.123Z");
        Instant expectedWholeSec = Instant.parse("2026-12-20T09:53:51Z");

        TelemetryPointResponse fromUtc7 = utc7Mapper.readValue(
                "{\"ts\":\"2026-12-20T16:53:51.123+07:00\",\"value\":1}",
                TelemetryPointResponse.class
        );
        assertEquals(expectedWithMillis, fromUtc7.ts());

        TelemetryPointResponse fromUtc = utc7Mapper.readValue(
                "{\"ts\":\"2026-12-20T09:53:51.123Z\",\"value\":1}",
                TelemetryPointResponse.class
        );
        assertEquals(expectedWithMillis, fromUtc.ts());

        TelemetryPointResponse fromLocalUtc7 = utc7Mapper.readValue(
                "{\"ts\":\"2026-12-20T16:53:51\",\"value\":1}",
                TelemetryPointResponse.class
        );
        assertEquals(expectedWholeSec, fromLocalUtc7.ts());

        TelemetryPointResponse fromEpoch = utc7Mapper.readValue(
                "{\"ts\":" + expectedWithMillis.toEpochMilli() + ",\"value\":1}",
                TelemetryPointResponse.class
        );
        assertEquals(expectedWithMillis, fromEpoch.ts());

        assertThrows(InvalidFormatException.class, () -> utc7Mapper.readValue(
                "{\"ts\":\"not-a-timestamp\",\"value\":1}",
                TelemetryPointResponse.class
        ));
    }

    @Test
    void queryParamConverter_ParsesUtc7OffsetUtcLocalAndEpochMillis() {
        Instant expected = Instant.parse("2026-12-20T09:00:00Z");

        assertEquals(expected, queryConverter.convert("2026-12-20T16:00:00+07:00"));
        assertEquals(expected, queryConverter.convert("2026-12-20T09:00:00Z"));
        assertEquals(expected, queryConverter.convert("2026-12-20T16:00:00"));
        assertEquals(expected, queryConverter.convert(String.valueOf(expected.toEpochMilli())));
        assertNull(queryConverter.convert("   "));
        assertThrows(IllegalArgumentException.class, () -> queryConverter.convert("invalid-ts"));
    }

    @Test
    void stompJacksonMessageConverter_UsesUtc7OffsetAndSnakeCase() {
        DefaultContentTypeResolver resolver = new DefaultContentTypeResolver();
        resolver.setDefaultMimeType(MimeTypeUtils.APPLICATION_JSON);
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter(utc7Mapper);
        converter.setContentTypeResolver(resolver);

        Instant sample = Instant.parse("2026-12-20T09:53:51.123Z");
        TelemetryStreamMessage streamMessage = new TelemetryStreamMessage(
                TelemetryStreamMessage.EVENT_TYPE,
                10L,
                2L,
                "dev-1",
                "tb-1",
                sample,
                Map.of("temperature_c", 28.5)
        );

        Message<?> converted = converter.toMessage(streamMessage, new MessageHeaderAccessor().getMessageHeaders());
        assertNotNull(converted);
        String json = new String((byte[]) converted.getPayload(), StandardCharsets.UTF_8);
        JsonNode node = utc7Mapper.readTree(json);
        assertEquals("2026-12-20T16:53:51.123+07:00", node.get("ts").asString());
        assertEquals("tb-1", node.get("tb_device_id").asString());
        assertEquals("Asia/Ho_Chi_Minh", JacksonTimeZoneConfig.APP_ZONE_ID.getId());
        assertEquals(TimeZone.getTimeZone("Asia/Ho_Chi_Minh").getRawOffset(), 7 * 3600 * 1000);
    }
}
