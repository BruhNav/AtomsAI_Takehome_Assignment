package com.atomsai.callcenter.controller;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.atomsai.callcenter.model.Agent;
import com.atomsai.callcenter.model.AgentStatus;
import com.atomsai.callcenter.model.Call;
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
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CallRepository callRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private EventRepository eventRepository;

    @Test
    void statsEndpointReturnsContractShapeForUnknownRun() throws Exception {
        mockMvc.perform(get("/api/stats").param("run_id", newRunId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_calls", is(0)))
                .andExpect(jsonPath("$.answered", is(0)))
                .andExpect(jsonPath("$.abandoned", is(0)))
                .andExpect(jsonPath("$.in_progress", is(0)))
                .andExpect(jsonPath("$.waiting", is(0)))
                .andExpect(jsonPath("$.avg_wait_seconds", is(0.0)))
                .andExpect(jsonPath("$.sla_percent", is(0.0)))
                .andExpect(jsonPath("$.agents.available", is(0)))
                .andExpect(jsonPath("$.agents.on_call", is(0)))
                .andExpect(jsonPath("$.agents.break", is(0)))
                .andExpect(jsonPath("$.agents.offline", is(0)));
    }

    @Test
    void dashboardEndpointReturnsEmptyRunSnapshot() throws Exception {
        String runId = newRunId();

        mockMvc.perform(get("/api/dashboard").param("run_id", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run_id", is(runId)))
                .andExpect(jsonPath("$.as_of", nullValue()))
                .andExpect(jsonPath("$.stats.total_calls", is(0)))
                .andExpect(jsonPath("$.waiting_calls.length()", is(0)))
                .andExpect(jsonPath("$.agents.length()", is(0)))
                .andExpect(jsonPath("$.recent_calls.length()", is(0)));
    }

    @Test
    void dashboardEndpointReturnsWaitingCallsAndCurrentAgents() throws Exception {
        String runId = newRunId();
        Instant queuedAt = Instant.parse("2026-01-15T23:50:00Z");
        Instant latestEventAt = queuedAt.plusSeconds(40);
        callRepository.upsert(new Call(
                runId,
                "call-1",
                "+15550000001",
                "support",
                queuedAt,
                null,
                null,
                null,
                null));
        agentRepository.upsert(new Agent(
                runId, "agent-1", "Sam", AgentStatus.AVAILABLE, latestEventAt));
        eventRepository.insertIfAbsent(new CallEvent(
                runId,
                "event-1",
                EventType.CALL_RINGING,
                latestEventAt,
                "call-1",
                "agent-1",
                Map.of(),
                latestEventAt));

        mockMvc.perform(get("/api/dashboard").param("run_id", runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.total_calls", is(1)))
                .andExpect(jsonPath("$.waiting_calls[0].call_id", is("call-1")))
                .andExpect(jsonPath("$.waiting_calls[0].wait_seconds", is(40)))
                .andExpect(jsonPath("$.agents[0].agent_id", is("agent-1")))
                .andExpect(jsonPath("$.agents[0].status", is("available")))
                .andExpect(jsonPath("$.recent_calls[0].outcome", is("waiting")));
    }

    @Test
    void bothEndpointsRequireRunId() throws Exception {
        mockMvc.perform(get("/api/stats"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field", is("run_id")))
                .andExpect(jsonPath("$.errors[0].code", is("REQUIRED")));

        mockMvc.perform(get("/api/dashboard").param("run_id", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field", is("run_id")))
                .andExpect(jsonPath("$.errors[0].code", is("REQUIRED")));
    }

    private static String newRunId() {
        return "dashboard-test-" + UUID.randomUUID();
    }
}
