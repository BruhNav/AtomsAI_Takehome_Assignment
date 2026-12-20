package com.atomsai.callcenter.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.atomsai.callcenter.model.Agent;
import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.Call;
import com.atomsai.callcenter.model.CallEndReason;
import com.atomsai.callcenter.model.CallEvent;
import com.atomsai.callcenter.model.EventType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class RepositoryTest {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private CallRepository callRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Test
    void insertsEventsOnceAndFindsLatestVendorTimestamp() {
        String runId = newRunId();
        Instant firstTime = Instant.parse("2026-01-15T23:50:00.000Z");
        Instant latestTime = Instant.parse("2026-01-15T23:51:00.250Z");
        CallEvent firstEvent = new CallEvent(
                runId, "event-1", EventType.CALL_QUEUED, firstTime,
                "call-1", null, Map.of("queue", "support"), firstTime);
        CallEvent latestEvent = new CallEvent(
                runId, "event-2", EventType.CALL_ANSWERED, latestTime,
                "call-1", "agent-1", Map.of(), latestTime);

        assertTrue(eventRepository.insertIfAbsent(firstEvent));
        assertFalse(eventRepository.insertIfAbsent(firstEvent));
        assertTrue(eventRepository.insertIfAbsent(latestEvent));
        assertEquals(latestTime, eventRepository.findLatestOccurredAt(runId).orElseThrow());
        assertTrue(eventRepository.findLatestOccurredAt("missing-run").isEmpty());
    }

    @Test
    void upsertsCallsAndScopesLookupsByRun() {
        String runId = newRunId();
        Instant queuedAt = Instant.parse("2026-01-15T23:50:00Z");
        Call initial = new Call(
                runId, "call-1", "+15550000001", "support",
                queuedAt, null, null, null, null);
        Call updated = new Call(
                runId, "call-1", "+15550000001", "support",
                queuedAt, queuedAt.plusSeconds(12), queuedAt.plusSeconds(40),
                CallEndReason.COMPLETED, "agent-1");

        callRepository.upsert(initial);
        assertEquals(initial, callRepository.findById(runId, "call-1").orElseThrow());
        callRepository.upsert(updated);

        assertEquals(updated, callRepository.findById(runId, "call-1").orElseThrow());
        assertEquals(1, callRepository.findByRunId(runId).size());
        assertTrue(callRepository.findById(newRunId(), "call-1").isEmpty());
    }

    @Test
    void upsertsAgentsAndScopesLookupsByRun() {
        String runId = newRunId();
        Instant statusAt = Instant.parse("2026-01-15T23:50:00Z");
        Agent initial = new Agent(runId, "agent-1", "Sam", AgentStatus.AVAILABLE, statusAt);
        Agent updated = new Agent(runId, "agent-1", "Sam", AgentStatus.ON_CALL, statusAt.plusSeconds(5));

        agentRepository.upsert(initial);
        assertEquals(initial, agentRepository.findById(runId, "agent-1").orElseThrow());
        agentRepository.upsert(updated);

        assertEquals(updated, agentRepository.findById(runId, "agent-1").orElseThrow());
        assertEquals(1, agentRepository.findByRunId(runId).size());
        assertTrue(agentRepository.findById(newRunId(), "agent-1").isEmpty());
    }

    private static String newRunId() {
        return "repository-test-" + UUID.randomUUID();
    }
}