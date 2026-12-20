package com.atomsai.callcenter.model;

import java.util.Arrays;
import java.util.Optional;

public enum EventType {
    CALL_QUEUED("call.queued"),
    CALL_RINGING("call.ringing"),
    CALL_ANSWERED("call.answered"),
    CALL_ENDED("call.ended"),
    AGENT_STATUS_CHANGED("agent.status_changed");

    private final String value;

    EventType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<EventType> fromValue(String value) {
        return Arrays.stream(values())
                .filter(eventType -> eventType.value.equals(value))
                .findFirst();
    }
}
