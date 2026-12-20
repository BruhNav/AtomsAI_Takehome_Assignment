package com.atomsai.callcenter.model;

import java.time.Instant;

public record Agent(
        String runId,
        String agentId,
        String name,
        AgentStatus status,
        Instant statusOccurredAt) {
}
