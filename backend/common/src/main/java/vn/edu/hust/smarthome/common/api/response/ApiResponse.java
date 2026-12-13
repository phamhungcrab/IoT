package vn.edu.hust.smarthome.common.api.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import lombok.Builder;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.time.Instant;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    @JsonProperty("success")
    private boolean success;

    @JsonProperty("message")
    private String message;

    @JsonProperty("code")
    private Integer code;

    @JsonProperty("data")
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private T data;

    @JsonProperty("error")
    private String error;

    @JsonProperty("trace_id")
    private String traceId;

    @JsonProperty("timestamp")
    @Builder.Default
    private Instant timestamp = Instant.now();

    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .data(data)
                .code(200)
                .build();
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .code(200)
                .build();
    }

    public static <T> ApiResponse<T> success(String message, T data, HttpStatus code) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .code(code.value())
                .build();
    }

    public static <T> ApiResponse<T> error(String error, HttpStatus code) {
        return ApiResponse.<T>builder()
                .success(false)
                .error(error)
                .code(code.value())
                .traceId(errorWithTraceId())
                .build();
    }

    public static <T> ApiResponse<T> message(String message) {
        return ApiResponse.<T>builder()
            .success(true)
            .message(message)
            .build();
    }

    private static String errorWithTraceId() {
        SpanContext spanContext = Span.current().getSpanContext();
        if (spanContext != null && spanContext.isValid()) {
            return spanContext.getTraceId();
        }
        return null;
    }
}
