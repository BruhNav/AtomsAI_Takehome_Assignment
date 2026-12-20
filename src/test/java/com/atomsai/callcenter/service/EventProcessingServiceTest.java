package com.atomsai.callcenter.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.Call;
import com.atomsai.callcenter.model.CallEndReason;
import com.atomsai.callcenter.model.CallEvent;
import com.atomsai.callcenter.model.EventType;
import com.atomsai.callcenter.repository.AgentRepository;
import com.atomsai.callcenter.repository.CallRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class EventProcessingServiceTest {

    @Autowired
    private EventProcessingService eventProcessingService;

    @Autowired
    private CallRepository callRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Test
    void rebuildsCallByOccurrenceTimeWhenEventsArriveOutOfOrder() {
        String runId = newRunId();
        Instant queuedAt = Instant.parse("2026-01-15T23:50:00Z");
        CallEvent ended = event(
                runId, "event-3", EventType.CALL_ENDED, queuedAt.plusSeconds(30),
                "call-1", null, Map.of("reason", "completed"));
        CallEvent answered = event(
                runId, "event-2", EventType.CALL_ANSWERED, queuedAt.plusSeconds(15),
                "call-1", "agent-1", Map.of());
        CallEvent queued = event(
                runId, "event-1", EventType.CALL_QUEUED, queuedAt,
                "call-1", null, Map.of("from", "+15550000001", "queue", "support"));

        assertTrue(eventProcessingService.process(ended));
        assertTrue(eventProcessingService.process(answered));
        assertTrue(eventProcessingService.process(queued));
        assertFalse(eventProcessingService.process(answered));

        Call call = callRepository.findById(runId, "call-1").orElseThrow();
        assertEquals(queuedAt, call.queuedAt());
        assertEquals(queuedAt.plusSeconds(15), call.answeredAt());
        assertEquals(queuedAt.plusSeconds(30), call.endedAt());
        assertEquals(CallEndReason.COMPLETED, call.endReason());
        assertEquals("agent-1", call.agentId());
    }

    @Test
    void doesNotReopenCallForRingingAfterItsEndTime() {
        String runId = newRunId();
        Instant queuedAt = Instant.parse("2026-01-15T23:50:00Z");
        eventProcessingService.process(event(
                runId, "event-1", EventType.CALL_QUEUED, queuedAt,
                "call-1", null, Map.of("from", "+15550000001", "queue", "support")));
        eventProcessingService.process(event(
                runId, "event-2", EventType.CALL_ANSWERED, queuedAt.plusSeconds(10),
                "call-1", "agent-1", Map.of()));
        eventProcessingService.process(event(
                runId, "event-3", EventType.CALL_ENDED, queuedAt.plusSeconds(20),
                "call-1", null, Map.of("reason", "completed")));

        assertTrue(eventProcessingService.process(event(
                runId, "event-4", EventType.CALL_RINGING, queuedAt.plusSeconds(25),
                "call-1", "agent-2", Map.of())));

        Call call = callRepository.findById(runId, "call-1").orElseThrow();
        assertEquals(queuedAt.plusSeconds(20), call.endedAt());
        assertEquals("agent-1", call.agentId());
    }

    @Test
    void abandonedEndDoesNotMarkAnAlreadyAnsweredCallAsAbandoned() {
        String runId = newRunId();
        Instant answeredAt = Instant.parse("2026-01-15T23:50:10Z");

        eventProcessingService.process(event(
                runId, "event-1", EventType.CALL_ANSWERED, answeredAt,
                "call-1", "agent-1", Map.of()));
        eventProcessingService.process(event(
                runId, "event-2", EventType.CALL_ENDED, answeredAt.plusSeconds(5),
                "call-1", null, Map.of("reason", "abandoned")));

        Call call = callRepository.findById(runId, "call-1").orElseThrow();
        assertEquals(answeredAt, call.answeredAt());
        assertEquals(answeredAt.plusSeconds(5), call.endedAt());
        assertNull(call.endReason());
    }

    @Test
    void derivesAgentStatusFromLatestOccurrenceTimeRatherThanArrivalOrder() {
        String runId = newRunId();
        Instant firstStatusAt = Instant.parse("2026-01-15T23:50:00Z");

        eventProcessingService.process(event(
                runId, "event-2", EventType.AGENT_STATUS_CHANGED, firstStatusAt.plusSeconds(10),
                null, "agent-1", Map.of("status", "break")));
        eventProcessingService.process(event(
                runId, "event-1", EventType.AGENT_STATUS_CHANGED, firstStatusAt,
                null, "agent-1", Map.of("status", "available", "name", "Sam")));

        var agent = agentRepository.findById(runId, "agent-1").orElseThrow();
        assertEquals(AgentStatus.BREAK, agent.status());
        assertEquals(firstStatusAt.plusSeconds(10), agent.statusOccurredAt());
        assertEquals("Sam", agent.name());
    }

    private static CallEvent event(
            String runId,
            String eventId,
            EventType type,
            Instant occurredAt,
            String callId,
            String agentId,
            Map<String, Object> data) {
        return new CallEvent(runId, eventId, type, occurredAt, callId, agentId, data, occurredAt);
    }

    private static String newRunId() {
        return "processing-test-" + UUID.randomUUID();
    }
}
