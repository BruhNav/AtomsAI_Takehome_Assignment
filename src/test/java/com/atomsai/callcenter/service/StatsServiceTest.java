package com.atomsai.callcenter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.atomsai.callcenter.model.Agent;
import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.Call;
import com.atomsai.callcenter.model.CallEndReason;
import com.atomsai.callcenter.model.CallEvent;
import com.atomsai.callcenter.model.EventType;
import com.atomsai.callcenter.repository.AgentRepository;
import com.atomsai.callcenter.repository.CallRepository;
import com.atomsai.callcenter.repository.EventRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class StatsServiceTest {

    private static final Instant BASE_TIME = Instant.parse("2026-01-15T23:50:00Z");

    @Autowired
    private StatsService statsService;

    @Autowired
    private CallRepository callRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private EventRepository eventRepository;

    @Test
    void calculatesStatsFromCurrentCallAndAgentState() {
        String runId = newRunId();
        callRepository.upsert(call(
                runId, "completed", 0, 20, 30, CallEndReason.COMPLETED));
        callRepository.upsert(call(
                runId, "in-progress", 5, 50, null, null));
        callRepository.upsert(call(
                runId, "answered-without-queue", null, 60, null, null));
        callRepository.upsert(call(
                runId, "abandoned", 0, null, 10, CallEndReason.ABANDONED));
        callRepository.upsert(call(
                runId, "abandoned-without-queue", null, null, 70, CallEndReason.ABANDONED));
        callRepository.upsert(call(
                runId, "waiting", 72, null, null, null));

        agentRepository.upsert(agent(runId, "available", AgentStatus.AVAILABLE));
        agentRepository.upsert(agent(runId, "on-call", AgentStatus.ON_CALL));
        agentRepository.upsert(agent(runId, "break", AgentStatus.BREAK));
        agentRepository.upsert(agent(runId, "offline", AgentStatus.OFFLINE));

        var stats = statsService.getStats(runId);

        assertEquals(6, stats.totalCalls());
        assertEquals(3, stats.answered());
        assertEquals(2, stats.abandoned());
        assertEquals(2, stats.inProgress());
        assertEquals(1, stats.waiting());
        assertEquals(32.5, stats.avgWaitSeconds());
        assertEquals(20.0, stats.slaPercent());
        assertEquals(1, stats.agents().available());
        assertEquals(1, stats.agents().onCall());
        assertEquals(1, stats.agents().onBreak());
        assertEquals(1, stats.agents().offline());
    }

    @Test
    void returnsZeroStatsForRunsWithoutEvents() {
        var stats = statsService.getStats(newRunId());

        assertEquals(0, stats.totalCalls());
        assertEquals(0, stats.answered());
        assertEquals(0, stats.abandoned());
        assertEquals(0, stats.inProgress());
        assertEquals(0, stats.waiting());
        assertEquals(0.0, stats.avgWaitSeconds());
        assertEquals(0.0, stats.slaPercent());
        assertEquals(0, stats.agents().available());
        assertEquals(0, stats.agents().onCall());
        assertEquals(0, stats.agents().onBreak());
        assertEquals(0, stats.agents().offline());
    }

    @Test
    void roundsAverageWaitAndServiceLevelToOneDecimalPlace() {
        String runId = newRunId();
        callRepository.upsert(new Call(
                runId,
                "at-sla-boundary",
                "+15550000001",
                "support",
                BASE_TIME,
                BASE_TIME.plusSeconds(20),
                null,
                null,
                "agent-1"));
        callRepository.upsert(new Call(
                runId,
                "over-sla-boundary",
                "+15550000002",
                "support",
                BASE_TIME,
                BASE_TIME.plusMillis(20_100),
                null,
                null,
                "agent-2"));
        callRepository.upsert(call(
                runId, "abandoned", 0, null, 10, CallEndReason.ABANDONED));

        var stats = statsService.getStats(runId);

        assertEquals(20.1, stats.avgWaitSeconds());
        assertEquals(33.3, stats.slaPercent());
    }

    @Test
    void dashboardUsesLatestRunEventAsSimulatedNow() {
        String runId = newRunId();
        callRepository.upsert(call(runId, "waiting", 72, null, null, null));
        callRepository.upsert(call(runId, "no-queue-time", null, null, null, null));
        agentRepository.upsert(agent(runId, "agent-1", AgentStatus.AVAILABLE));
        Instant latestEventAt = BASE_TIME.plusSeconds(100);
        assertTrue(eventRepository.insertIfAbsent(new CallEvent(
                runId,
                "latest-event",
                EventType.CALL_QUEUED,
                latestEventAt,
                "waiting",
                null,
                Map.of("from", "+15550000001", "queue", "support"),
                latestEventAt)));

        var dashboard = statsService.getDashboard(runId);

        assertEquals(latestEventAt, dashboard.asOf());
        assertEquals(2, dashboard.waitingCalls().size());
        assertEquals("waiting", dashboard.waitingCalls().getFirst().callId());
        assertEquals(28L, dashboard.waitingCalls().getFirst().waitSeconds());
        assertEquals("no-queue-time", dashboard.waitingCalls().get(1).callId());
        assertNull(dashboard.waitingCalls().get(1).waitSeconds());
        assertEquals("available", dashboard.agents().getFirst().status());
        assertEquals("waiting", dashboard.recentCalls().getFirst().outcome());
    }

    @Test
    void callAnsweredAndEndedWithAbandonedReasonIsNotCountedAsAbandoned() {
        String runId = newRunId();
        callRepository.upsert(call(
                runId, "answered-then-ended", 0, 5, 15, CallEndReason.ABANDONED));

        var stats = statsService.getStats(runId);

        assertEquals(1, stats.answered());
        assertEquals(0, stats.abandoned());
        assertEquals(0, stats.inProgress());
    }

    private static Call call(
            String runId,
            String callId,
            Integer queuedSeconds,
            Integer answeredSeconds,
            Integer endedSeconds,
            CallEndReason endReason) {
        return new Call(
                runId,
                callId,
                "+15550000001",
                "support",
                at(queuedSeconds),
                at(answeredSeconds),
                at(endedSeconds),
                endReason,
                answeredSeconds == null ? null : "agent-1");
    }

    private static Agent agent(String runId, String agentId, AgentStatus status) {
        return new Agent(runId, agentId, agentId, status, BASE_TIME);
    }

    private static Instant at(Integer seconds) {
        return seconds == null ? null : BASE_TIME.plusSeconds(seconds);
    }

    private static String newRunId() {
        return "stats-test-" + UUID.randomUUID();
    }
}
