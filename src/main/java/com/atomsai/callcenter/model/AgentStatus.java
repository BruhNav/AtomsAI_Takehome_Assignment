package com.atomsai.callcenter.model;

import java.util.Arrays;
import java.util.Optional;

public enum AgentStatus {
    AVAILABLE("available"),
    ON_CALL("on_call"),
    BREAK("break"),
    OFFLINE("offline");

    private final String value;

    AgentStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<AgentStatus> fromValue(String value) {
        return Arrays.stream(values())
                .filter(status -> status.value.equals(value))
                .findFirst();
    }
}
