package vn.edu.hust.smarthome.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Instant;
import java.time.format.DateTimeParseException;

@Configuration
public class WebTimeZoneConfig implements WebMvcConfigurer {

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new StringToInstantConverter());
    }

    public static final class StringToInstantConverter implements Converter<String, Instant> {
        @Override
        public Instant convert(String source) {
            if (source == null || source.isBlank()) {
                return null;
            }
            try {
                return JacksonTimeZoneConfig.parseInstant(source);
            } catch (DateTimeParseException | NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid timestamp format: " + source, ex);
            }
        }
    }
}
