package vn.edu.hust.smarthome.common.api.response;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.kafka.event.BaseEvent;
import vn.edu.hust.smarthome.common.kafka.payload.UserCreatedPayload;
import vn.edu.hust.smarthome.common.kafka.payload.UserDeletedPayload;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class CommonJsonSnakeCaseTest {

    private static final Pattern SNAKE_CASE_KEY = Pattern.compile("^[a-z0-9]+(_[a-z0-9]+)*$");

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void apiResponseAndOperationResponses_SerializeStrictlySnakeCase() throws Exception {
        ApiResponse<OperationResponse> apiResponse = ApiResponse.<OperationResponse>builder()
                .success(false)
                .message("Operation failed")
                .code(HttpStatus.BAD_REQUEST.value())
                .data(OperationResponse.builder().operationId("op-123").build())
                .error("Bad request")
                .traceId("0123456789abcdef0123456789abcdef")
                .timestamp(Instant.parse("2026-12-13T13:15:00Z"))
                .build();

        JsonNode apiTree = jsonMapper.readTree(jsonMapper.writeValueAsString(apiResponse));
        assertAllKeysSnakeCase(apiTree);
        assertTrue(apiTree.has("trace_id"));
        assertFalse(apiTree.has("traceId"));
        assertEquals("op-123", apiTree.get("data").get("operation_id").asText());
        assertFalse(apiTree.get("data").has("operationId"));

        BatchOperationResponse<String, String> batch = BatchOperationResponse.of(
                2,
                List.of("ok"),
                List.of(OperationFailure.invalidRequest().body("Invalid item", "bad-1"))
        );
        JsonNode batchTree = jsonMapper.readTree(jsonMapper.writeValueAsString(batch));
        assertAllKeysSnakeCase(batchTree);
        assertTrue(batchTree.has("success_count"));
        assertTrue(batchTree.has("failed_count"));
        assertFalse(batchTree.has("successCount"));
        assertFalse(batchTree.has("failedCount"));
    }

    @Test
    void baseEventAndPayloads_UseSnakeCaseOnly() throws Exception {
        BaseEvent<UserCreatedPayload> createdEvent = BaseEvent.<UserCreatedPayload>builder()
                .eventId("evt-1")
                .eventType("USER_CREATED")
                .timestamp(LocalDateTime.of(2026, 12, 13, 14, 0, 0))
                .payload(UserCreatedPayload.builder()
                        .id("u-1")
                        .username("tester")
                        .email("tester@smarthome.local")
                        .build())
                .build();

        String createdJson = jsonMapper.writeValueAsString(createdEvent);
        JsonNode createdTree = jsonMapper.readTree(createdJson);
        assertAllKeysSnakeCase(createdTree);
        assertEquals("evt-1", createdTree.get("event_id").asText());
        assertEquals("USER_CREATED", createdTree.get("event_type").asText());
        assertFalse(createdTree.has("eventId"));
        assertFalse(createdTree.has("eventType"));

        BaseEvent<?> snakeDeserialized = jsonMapper.readValue(
                "{\"event_id\":\"evt-2\",\"event_type\":\"USER_DELETED\",\"payload\":{\"id\":\"u-2\",\"username\":\"u2\",\"email\":\"u2@example.com\"}}",
                jsonMapper.getTypeFactory().constructParametricType(BaseEvent.class, UserDeletedPayload.class)
        );
        assertEquals("evt-2", snakeDeserialized.getEventId());
        assertEquals("USER_DELETED", snakeDeserialized.getEventType());
        assertInstanceOf(UserDeletedPayload.class, snakeDeserialized.getPayload());

        BaseEvent<?> camelIgnored = jsonMapper.readValue(
                "{\"eventId\":\"evt-camel\",\"eventType\":\"USER_DELETED\"}",
                BaseEvent.class
        );
        assertNull(camelIgnored.getEventId());
        assertNull(camelIgnored.getEventType());
    }

    private static void assertAllKeysSnakeCase(JsonNode node) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> {
                String key = entry.getKey();
                assertTrue(SNAKE_CASE_KEY.matcher(key).matches(), "Expected snake_case key but found: " + key);
                assertAllKeysSnakeCase(entry.getValue());
            });
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                assertAllKeysSnakeCase(child);
            }
        }
    }
}
