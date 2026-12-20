package com.atomsai.callcenter.model;

import java.time.Instant;

public record Call(
        String runId,
        String callId,
        String caller,
        String queue,
        Instant queuedAt,
        Instant answeredAt,
        Instant endedAt,
        CallEndReason endReason,
        String agentId) {
}
