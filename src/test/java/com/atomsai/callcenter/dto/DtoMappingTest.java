package com.atomsai.callcenter.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class DtoMappingTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void mapsWebhookPayloadNamesAndPreservesUnknownEventTypes() throws Exception {
        String payload = """
                {
                  "event_id": "event-1",
                  "run_id": "run-1",
                  "type": "future.event",
                  "occurred_at": "2026-01-15T23:52:07.000Z",
                  "data": {"extra": true}
                }
                """;

        WebhookEventDTO event = objectMapper.readValue(payload, WebhookEventDTO.class);

        assertEquals("event-1", event.eventId());
        assertEquals("future.event", event.type());
        assertEquals(true, event.data().get("extra").asBoolean());
    }

    @Test
    void serializesStatsUsingContractFieldNames() throws Exception {
        var stats = new StatsResponseDTO(
                40, 30, 7, 4, 3, 24.4, 37.8,
                new StatsResponseDTO.AgentCounts(3, 4, 1, 0));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(stats));

        assertEquals(40, json.get("total_calls").asLong());
        assertEquals(4, json.get("in_progress").asLong());
        assertEquals(4, json.get("agents").get("on_call").asLong());
        assertEquals(1, json.get("agents").get("break").asLong());
    }

    @Test
    void serializesStructuredErrorDetailsAndContext() throws Exception {
        var response = new ErrorResponseDTO(
                List.of(new ErrorResponseDTO.ValidationError(
                        "data.reason", "INVALID_ENUM", "Unsupported reason", "unknown")),
                new ErrorResponseDTO.Context("event-1", "run-1", "call.ended", "call-1"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));

        assertEquals("data.reason", json.get("errors").get(0).get("field").asText());
        assertEquals("unknown", json.get("errors").get(0).get("received").asText());
        assertEquals("call-1", json.get("context").get("callId").asText());
    }
}
