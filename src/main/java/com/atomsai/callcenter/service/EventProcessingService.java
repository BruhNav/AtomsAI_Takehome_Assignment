package com.atomsai.callcenter.service;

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
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventProcessingService {

    private final EventRepository eventRepository;
    private final CallRepository callRepository;
    private final AgentRepository agentRepository;

    public EventProcessingService(
            EventRepository eventRepository,
            CallRepository callRepository,
            AgentRepository agentRepository) {
        this.eventRepository = eventRepository;
        this.callRepository = callRepository;
        this.agentRepository = agentRepository;
    }

    @Transactional
    public boolean process(CallEvent event) {
        if (!eventRepository.insertIfAbsent(event)) {
            return false;
        }

        if (event.type() == EventType.AGENT_STATUS_CHANGED) {
            rebuildAgent(event.runId(), event.agentId());
        } else {
            rebuildCall(event.runId(), event.callId());
        }

        return true;
    }

    private void rebuildCall(String runId, String callId) {
        if (callId == null) {
            throw new IllegalArgumentException("Call event must include callId");
        }

        List<CallEvent> events = eventRepository.findByRunAndCall(runId, callId);
        String caller = null;
        String queue = null;
        Instant queuedAt = null;
        Instant answeredAt = null;
        Instant endedAt = null;
        CallEndReason endReason = null;
        String agentId = null;
        boolean ended = false;

        for (CallEvent event : events) {
            if (ended) {
                continue;
            }

            switch (event.type()) {
                case CALL_QUEUED -> {
                    if (queuedAt == null) {
                        caller = requiredDataString(event, "from");
                        queue = requiredDataString(event, "queue");
                        queuedAt = event.occurredAt();
                    }
                }
                case CALL_RINGING -> {
                    if (answeredAt == null) {
                        agentId = event.agentId();
                    }
                }
                case CALL_ANSWERED -> {
                    if (answeredAt == null) {
                        answeredAt = event.occurredAt();
                        agentId = event.agentId();
                    }
                }
                case CALL_ENDED -> {
                    endedAt = event.occurredAt();
                    CallEndReason eventReason = CallEndReason.fromValue(
                                    requiredDataString(event, "reason"))
                            .orElseThrow(() -> new IllegalStateException(
                                    "Unknown call end reason in event " + event.eventId()));
                    endReason = eventReason == CallEndReason.ABANDONED && answeredAt != null
                            ? null
                            : eventReason;
                    ended = true;
                }
                case AGENT_STATUS_CHANGED -> {
                    // Agent status events are projected independently.
                }
            }
        }

        callRepository.upsert(new Call(
                runId, callId, caller, queue, queuedAt, answeredAt, endedAt, endReason, agentId));
    }

    private void rebuildAgent(String runId, String agentId) {
        if (agentId == null) {
            throw new IllegalArgumentException("Agent status event must include agentId");
        }

        List<CallEvent> events = eventRepository.findByRunAndAgent(runId, agentId);
        String name = null;
        AgentStatus status = null;
        Instant statusOccurredAt = null;

        for (CallEvent event : events) {
            if (event.type() != EventType.AGENT_STATUS_CHANGED) {
                continue;
            }

            status = AgentStatus.fromValue(requiredDataString(event, "status"))
                    .orElseThrow(() -> new IllegalStateException(
                            "Unknown agent status in event " + event.eventId()));
            statusOccurredAt = event.occurredAt();
            String eventName = optionalDataString(event, "name");
            if (eventName != null) {
                name = eventName;
            }
        }

        agentRepository.upsert(new Agent(runId, agentId, name, status, statusOccurredAt));
    }

    private static String requiredDataString(CallEvent event, String field) {
        String value = optionalDataString(event, field);
        if (value == null) {
            throw new IllegalStateException(
                    "Event " + event.eventId() + " is missing data." + field);
        }
        return value;
    }

    private static String optionalDataString(CallEvent event, String field) {
        Map<String, Object> data = event.data();
        Object value = data == null ? null : data.get(field);
        return value instanceof String stringValue ? stringValue : null;
    }
}
