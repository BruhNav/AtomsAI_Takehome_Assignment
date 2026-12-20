package com.atomsai.callcenter.model;

import java.time.Instant;
import java.util.Map;

public record CallEvent(
        String runId,
        String eventId,
        EventType type,
        Instant occurredAt,
        String callId,
        String agentId,
        Map<String, Object> data,
        Instant receivedAt) {
}
