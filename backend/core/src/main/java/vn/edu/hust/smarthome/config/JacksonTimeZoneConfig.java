package vn.edu.hust.smarthome.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.TimeZone;
import java.util.regex.Pattern;

@Configuration
public class JacksonTimeZoneConfig {

    public static final ZoneId APP_ZONE_ID = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final DateTimeFormatter ISO_OFFSET_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private static final Pattern EPOCH_MILLIS_PATTERN = Pattern.compile("^-?\\d+$");

    public static String formatInstant(Instant value) {
        return ISO_OFFSET_FORMATTER.format(value.atZone(APP_ZONE_ID).toOffsetDateTime());
    }

    public static Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (EPOCH_MILLIS_PATTERN.matcher(trimmed).matches()) {
            return Instant.ofEpochMilli(Long.parseLong(trimmed));
        }
        try {
            return OffsetDateTime.parse(trimmed, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant();
        } catch (DateTimeParseException ex) {
            return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(APP_ZONE_ID)
                    .toInstant();
        }
    }

    public static SimpleModule utc7TimeModule() {
        SimpleModule module = new SimpleModule("Utc7TimeModule");
        module.addSerializer(Instant.class, new ValueSerializer<Instant>() {
            @Override
            public void serialize(Instant value, JsonGenerator gen, SerializationContext ctxt)
                    throws JacksonException {
                if (value == null) {
                    gen.writeNull();
                } else {
                    gen.writeString(formatInstant(value));
                }
            }
        });
        module.addDeserializer(Instant.class, new ValueDeserializer<Instant>() {
            @Override
            public Instant deserialize(JsonParser p, DeserializationContext ctxt)
                    throws JacksonException {
                JsonToken token = p.currentToken();
                if (token == JsonToken.VALUE_NULL) {
                    return null;
                }
                if (token == JsonToken.VALUE_NUMBER_INT) {
                    return Instant.ofEpochMilli(p.getLongValue());
                }
                String text = p.getString();
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return parseInstant(text);
                } catch (DateTimeParseException | NumberFormatException ex) {
                    return (Instant) ctxt.handleWeirdStringValue(
                            Instant.class,
                            text,
                            "Invalid ISO-8601 timestamp: " + ex.getMessage()
                    );
                }
            }
        });
        return module;
    }

    @Bean
    public JsonMapperBuilderCustomizer utc7JacksonCustomizer() {
        return builder -> builder
                .defaultTimeZone(TimeZone.getTimeZone(APP_ZONE_ID))
                .addModule(utc7TimeModule());
    }
}
