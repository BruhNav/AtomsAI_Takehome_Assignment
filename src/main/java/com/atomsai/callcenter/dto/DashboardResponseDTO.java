package com.atomsai.callcenter.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public record DashboardResponseDTO(
        @JsonProperty("run_id") String runId,
        @JsonProperty("as_of") Instant asOf,
        StatsResponseDTO stats,
        @JsonProperty("waiting_calls") List<WaitingCall> waitingCalls,
        List<AgentSummary> agents,
        @JsonProperty("recent_calls") List<RecentCall> recentCalls) {

    public record WaitingCall(
            @JsonProperty("call_id") String callId,
            String caller,
            String queue,
            @JsonProperty("queued_at") Instant queuedAt,
            @JsonProperty("wait_seconds") Long waitSeconds) {
    }

    public record AgentSummary(
            @JsonProperty("agent_id") String agentId,
            String name,
            String status) {
    }

    public record RecentCall(
            @JsonProperty("call_id") String callId,
            String caller,
            String queue,
            @JsonProperty("agent_id") String agentId,
            @JsonProperty("queued_at") Instant queuedAt,
            @JsonProperty("answered_at") Instant answeredAt,
            @JsonProperty("ended_at") Instant endedAt,
            String outcome) {
    }
}
