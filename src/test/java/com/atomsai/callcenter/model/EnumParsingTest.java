package com.atomsai.callcenter.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnumParsingTest {

    @Test
    void parsesKnownWireValues() {
        assertEquals(EventType.CALL_QUEUED, EventType.fromValue("call.queued").orElseThrow());
        assertEquals(CallEndReason.ABANDONED, CallEndReason.fromValue("abandoned").orElseThrow());
        assertEquals(AgentStatus.ON_CALL, AgentStatus.fromValue("on_call").orElseThrow());
    }

    @Test
    void returnsEmptyForUnknownValues() {
        assertTrue(EventType.fromValue("future.event").isEmpty());
        assertTrue(EventType.fromValue(null).isEmpty());
        assertTrue(CallEndReason.fromValue("unknown").isEmpty());
        assertTrue(AgentStatus.fromValue("unknown").isEmpty());
    }
}
