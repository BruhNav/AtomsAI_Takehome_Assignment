package com.atomsai.callcenter.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record StatsResponseDTO(
        @JsonProperty("total_calls") long totalCalls,
        long answered,
        long abandoned,
        @JsonProperty("in_progress") long inProgress,
        long waiting,
        @JsonProperty("avg_wait_seconds") double avgWaitSeconds,
        @JsonProperty("sla_percent") double slaPercent,
        AgentCounts agents) {

    public record AgentCounts(
            long available,
            @JsonProperty("on_call") long onCall,
            @JsonProperty("break") long onBreak,
            long offline) {
    }
}
