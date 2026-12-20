package com.atomsai.callcenter.controller;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebhookControllerTest {

    private static final String SECRET = "test-webhook-secret";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void acceptsAndDeduplicatesValidSignedEvents() throws Exception {
        String body = """
                {
                  "event_id":"event-1",
                  "run_id":"run-1",
                  "type":"call.queued",
                  "occurred_at":"2026-01-15T23:50:00.000Z",
                  "call_id":"call-1",
                  "data":{"from":"+15550000001","queue":"support"}
                }
                """;
        String signature = signature(body);

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature)
                        .content(body))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature)
                        .content(body))
                .andExpect(status().isNoContent());

        Integer eventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM events WHERE run_id = ? AND event_id = ?",
                Integer.class,
                "run-1",
                "event-1");
        Integer callCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM calls WHERE run_id = ? AND call_id = ?",
                Integer.class,
                "run-1",
                "call-1");
        assertEquals(1, eventCount);
        assertEquals(1, callCount);
    }

    @Test
    void rejectsInvalidSignatureBeforeParsingPayload() throws Exception {
        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", "sha256=" + "0".repeat(64))
                        .content("{invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_SIGNATURE")));
    }

    @Test
    void rejectsMissingOrMalformedSignature() throws Exception {
        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_SIGNATURE")));

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", "sha256=not-a-digest")
                        .content("{invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_SIGNATURE")));
    }

    @Test
    void rejectsBodyChangedAfterSigning() throws Exception {
        String signedBody = """
                {"event_id":"event-4","run_id":"run-1","type":"future.event",
                 "occurred_at":"2026-01-15T23:50:00.000Z"}
                """;
        String changedBody = signedBody.replace("event-4", "event-5");

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature(signedBody))
                        .content(changedBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_SIGNATURE")));
    }

    @Test
    void returnsStructuredBadRequestForMalformedJson() throws Exception {
        String body = "{invalid";

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature(body))
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_JSON")));
    }

    @Test
    void rejectsInvalidTimestampWithFieldPath() throws Exception {
        String body = """
                {
                  "event_id":"event-2",
                  "run_id":"run-1",
                  "type":"call.queued",
                  "occurred_at":"not-a-timestamp",
                  "call_id":"call-2",
                  "data":{"from":"+15550000002","queue":"support"}
                }
                """;

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature(body))
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field", is("occurred_at")))
                .andExpect(jsonPath("$.errors[0].code", is("INVALID_DATE")))
                .andExpect(jsonPath("$.context.eventId", is("event-2")));
    }

    @Test
    void reportsInvalidDataObjectWithoutRedundantFieldErrors() throws Exception {
        String body = """
                {
                  "event_id":"event-6",
                  "run_id":"run-1",
                  "type":"call.queued",
                  "occurred_at":"2026-01-15T23:50:00.000Z",
                  "call_id":"call-6",
                  "data":null
                }
                """;

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature(body))
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()", is(1)))
                .andExpect(jsonPath("$.errors[0].field", is("data")));
    }

    @Test
    void acknowledgesUnknownEventTypesWithoutPersistingThem() throws Exception {
        String body = """
                {
                  "event_id":"event-3",
                  "run_id":"run-1",
                  "type":"future.event",
                  "occurred_at":"2026-01-15T23:50:00.000Z"
                }
                """;

        mockMvc.perform(post("/webhooks/calls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature(body))
                        .content(body))
                .andExpect(status().isNoContent());

        Integer eventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM events WHERE run_id = ? AND event_id = ?",
                Integer.class,
                "run-1",
                "event-3");
        assertEquals(0, eventCount);
    }

    private static String signature(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(
                mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
