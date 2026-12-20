package com.atomsai.callcenter.dto;

import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.CallEndReason;
import com.atomsai.callcenter.model.CallEvent;
import com.atomsai.callcenter.model.EventType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class WebhookEventMapper {

    private static final TypeReference<Map<String, Object>> EVENT_DATA_TYPE =
            new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public WebhookEventMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Result validateAndMap(JsonNode payload, Instant receivedAt) {
        List<ErrorResponseDTO.ValidationError> errors = new ArrayList<>();
        if (payload == null || !payload.isObject()) {
            addError(errors, "payload", "INVALID_TYPE", "Webhook payload must be a JSON object", payload);
            return Result.invalid(errors, context(null));
        }

        String eventId = requiredString(payload, "event_id", "event_id", errors);
        String runId = requiredString(payload, "run_id", "run_id", errors);
        String type = requiredString(payload, "type", "type", errors);
        String occurredAtValue =
                requiredString(payload, "occurred_at", "occurred_at", errors);

        Instant occurredAt = null;
        if (occurredAtValue != null) {
            try {
                occurredAt = Instant.parse(occurredAtValue);
            } catch (DateTimeParseException exception) {
                addError(
                        errors,
                        "occurred_at",
                        "INVALID_DATE",
                        "occurred_at must be a parseable ISO-8601 timestamp",
                        payload.get("occurred_at"));
            }
        }

        if (!errors.isEmpty()) {
            return Result.invalid(errors, context(payload));
        }

        EventType eventType = EventType.fromValue(type).orElse(null);
        if (eventType == null) {
            return Result.unknown();
        }

        String callId = null;
        String agentId = null;
        if (requiresCallId(eventType)) {
            callId = requiredString(payload, "call_id", "call_id", errors);
        }
        if (requiresAgentId(eventType)) {
            agentId = requiredString(payload, "agent_id", "agent_id", errors);
        }

        JsonNode dataNode = payload.get("data");
        validateEventData(eventType, dataNode, errors);

        if (!errors.isEmpty()) {
            return Result.invalid(errors, context(payload));
        }

        WebhookEventDTO dto = new WebhookEventDTO(
                eventId,
                runId,
                type,
                occurredAtValue,
                callId,
                agentId,
                dataNode);
        return Result.supported(new CallEvent(
                dto.runId(),
                dto.eventId(),
                eventType,
                occurredAt,
                dto.callId(),
                dto.agentId(),
                readData(dto.data()),
                receivedAt));
    }

    private void validateEventData(
            EventType eventType,
            JsonNode data,
            List<ErrorResponseDTO.ValidationError> errors) {
        switch (eventType) {
            case CALL_QUEUED -> {
                if (!requireObject(data, errors)) {
                    return;
                }
                requiredString(data, "from", "data.from", errors);
                requiredString(data, "queue", "data.queue", errors);
            }
            case CALL_ENDED -> {
                if (!requireObject(data, errors)) {
                    return;
                }
                JsonNode reasonNode = data.get("reason");
                String reason = requiredString(data, "reason", "data.reason", errors);
                if (reason != null && CallEndReason.fromValue(reason).isEmpty()) {
                    addError(
                            errors,
                            "data.reason",
                            "INVALID_ENUM",
                            "data.reason must be \"completed\" or \"abandoned\"",
                            reasonNode);
                }
            }
            case AGENT_STATUS_CHANGED -> {
                if (!requireObject(data, errors)) {
                    return;
                }
                JsonNode statusNode = data.get("status");
                String status = requiredString(data, "status", "data.status", errors);
                if (status != null && AgentStatus.fromValue(status).isEmpty()) {
                    addError(
                            errors,
                            "data.status",
                            "INVALID_ENUM",
                            "data.status must be \"available\", \"on_call\", \"break\", or \"offline\"",
                            statusNode);
                }
                JsonNode name = data.get("name");
                if (name != null && !name.isNull() && !name.isTextual()) {
                    addError(
                            errors,
                            "data.name",
                            "INVALID_TYPE",
                            "data.name must be a string when provided",
                            name);
                }
            }
            case CALL_RINGING, CALL_ANSWERED -> {
                // These event types have no required data fields.
            }
        }
    }

    private boolean requireObject(
            JsonNode data,
            List<ErrorResponseDTO.ValidationError> errors) {
        if (data == null) {
            addError(errors, "data", "REQUIRED", "data is required", null);
            return false;
        }
        if (!data.isObject()) {
            addError(errors, "data", "INVALID_TYPE", "data must be an object", data);
            return false;
        }
        return true;
    }

    private String requiredString(
            JsonNode parent,
            String property,
            String field,
            List<ErrorResponseDTO.ValidationError> errors) {
        JsonNode value = parent == null ? null : parent.get(property);
        if (value == null) {
            addError(errors, field, "REQUIRED", field + " is required", null);
            return null;
        }
        if (!value.isTextual()) {
            addError(errors, field, "INVALID_TYPE", field + " must be a string", value);
            return null;
        }
        String text = value.asText().trim();
        if (text.isEmpty()) {
            addError(errors, field, "REQUIRED", field + " must be a non-empty string", value);
            return null;
        }
        return text;
    }

    private Map<String, Object> readData(JsonNode data) {
        if (data == null || !data.isObject()) {
            return Map.of();
        }
        return objectMapper.convertValue(data, EVENT_DATA_TYPE);
    }

    private static boolean requiresCallId(EventType eventType) {
        return eventType != EventType.AGENT_STATUS_CHANGED;
    }

    private static boolean requiresAgentId(EventType eventType) {
        return eventType == EventType.CALL_RINGING
                || eventType == EventType.CALL_ANSWERED
                || eventType == EventType.AGENT_STATUS_CHANGED;
    }

    private static ErrorResponseDTO.Context context(JsonNode payload) {
        return new ErrorResponseDTO.Context(
                contextValue(payload, "event_id"),
                contextValue(payload, "run_id"),
                contextValue(payload, "type"),
                contextValue(payload, "call_id"));
    }

    private static String contextValue(JsonNode payload, String property) {
        if (payload == null || !payload.isObject()) {
            return null;
        }
        JsonNode value = payload.get(property);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            return null;
        }
        return value.asText().trim();
    }

    private static void addError(
            List<ErrorResponseDTO.ValidationError> errors,
            String field,
            String code,
            String message,
            JsonNode received) {
        errors.add(new ErrorResponseDTO.ValidationError(
                field, code, message, summarize(received)));
    }

    private static String summarize(JsonNode value) {
        if (value == null) {
            return "missing";
        }
        if (value.isNull()) {
            return "null";
        }
        if (value.isTextual()) {
            String text = value.asText();
            return text.length() > 120 ? text.substring(0, 117) + "..." : text;
        }
        if (value.isObject()) {
            return "object";
        }
        if (value.isArray()) {
            return "array";
        }
        return value.asText();
    }

    public record Result(
            boolean supported,
            CallEvent event,
            ErrorResponseDTO error) {

        private static Result supported(CallEvent event) {
            return new Result(true, event, null);
        }

        private static Result unknown() {
            return new Result(false, null, null);
        }

        private static Result invalid(
                List<ErrorResponseDTO.ValidationError> errors,
                ErrorResponseDTO.Context context) {
            return new Result(false, null, new ErrorResponseDTO(List.copyOf(errors), context));
        }
    }
}
