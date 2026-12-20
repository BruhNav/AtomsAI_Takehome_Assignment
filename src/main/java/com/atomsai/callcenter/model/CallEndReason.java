package com.atomsai.callcenter.model;

import java.util.Arrays;
import java.util.Optional;

public enum CallEndReason {
    COMPLETED("completed"),
    ABANDONED("abandoned");

    private final String value;

    CallEndReason(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<CallEndReason> fromValue(String value) {
        return Arrays.stream(values())
                .filter(reason -> reason.value.equals(value))
                .findFirst();
    }
}
