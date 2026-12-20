package com.atomsai.callcenter.dto;

import java.util.List;

public record ErrorResponseDTO(
        List<ValidationError> errors,
        Context context) {

    public record ValidationError(
            String field,
            String code,
            String message,
            String received) {
    }

    public record Context(
            String eventId,
            String runId,
            String type,
            String callId) {
    }
}
