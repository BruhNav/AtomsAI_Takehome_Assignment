package com.atomsai.callcenter.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

public record WebhookEventDTO(
        @JsonProperty("event_id") String eventId,
        @JsonProperty("run_id") String runId,
        String type,
        @JsonProperty("occurred_at") String occurredAt,
        @JsonProperty("call_id") String callId,
        @JsonProperty("agent_id") String agentId,
        JsonNode data) {
}
