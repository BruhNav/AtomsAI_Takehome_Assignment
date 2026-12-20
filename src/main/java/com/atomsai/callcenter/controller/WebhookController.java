package com.atomsai.callcenter.controller;

import com.atomsai.callcenter.dto.ErrorResponseDTO;
import com.atomsai.callcenter.dto.WebhookEventMapper;
import com.atomsai.callcenter.security.SignatureValidator;
import com.atomsai.callcenter.service.EventProcessingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WebhookController {

    private final SignatureValidator signatureValidator;
    private final ObjectMapper objectMapper;
    private final WebhookEventMapper webhookEventMapper;
    private final EventProcessingService eventProcessingService;

    public WebhookController(
            SignatureValidator signatureValidator,
            ObjectMapper objectMapper,
            EventProcessingService eventProcessingService) {
        this.signatureValidator = signatureValidator;
        this.objectMapper = objectMapper;
        this.webhookEventMapper = new WebhookEventMapper(objectMapper);
        this.eventProcessingService = eventProcessingService;
    }

    @PostMapping(path = "/webhooks/calls", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> receive(
            @RequestBody(required = false) byte[] rawBody,
            @RequestHeader(name = "X-Signature", required = false) String signature) {
        if (!signatureValidator.isValid(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(error("signature", "INVALID_SIGNATURE", "Webhook signature is invalid"));
        }

        JsonNode payload;
        try {
            payload = objectMapper.readTree(rawBody);
        } catch (IOException exception) {
            return ResponseEntity.badRequest()
                    .body(error("payload", "INVALID_JSON", "Request body must contain valid JSON"));
        }

        WebhookEventMapper.Result result =
                webhookEventMapper.validateAndMap(payload, Instant.now());
        if (result.error() != null) {
            return ResponseEntity.badRequest().body(result.error());
        }
        if (!result.supported()) {
            return ResponseEntity.noContent().build();
        }

        eventProcessingService.process(result.event());
        return ResponseEntity.noContent().build();
    }

    private static ErrorResponseDTO error(String field, String code, String message) {
        return new ErrorResponseDTO(
                List.of(new ErrorResponseDTO.ValidationError(field, code, message, "unavailable")),
                new ErrorResponseDTO.Context(null, null, null, null));
    }
}
