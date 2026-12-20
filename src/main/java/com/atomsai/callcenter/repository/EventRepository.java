package com.atomsai.callcenter.repository;

import com.atomsai.callcenter.model.CallEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EventRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public EventRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public boolean insertIfAbsent(CallEvent event) {
        String sql = """
                INSERT OR IGNORE INTO events (
                    run_id, event_id, type, occurred_at, call_id, agent_id, data, received_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;

        int inserted;
        try {
            inserted = jdbcTemplate.update(
                    sql,
                    event.runId(),
                    event.eventId(),
                    event.type().value(),
                    event.occurredAt().toString(),
                    event.callId(),
                    event.agentId(),
                    objectMapper.writeValueAsString(event.data()),
                    event.receivedAt().toString());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize call event data", exception);
        }

        return inserted == 1;
    }

    public Optional<Instant> findLatestOccurredAt(String runId) {
        String sql = """
                SELECT occurred_at
                FROM events
                WHERE run_id = ?
                ORDER BY julianday(occurred_at) DESC
                LIMIT 1
                """;

        return jdbcTemplate.query(sql, resultSet -> {
            if (!resultSet.next()) {
                return Optional.empty();
            }
            return Optional.of(Instant.parse(resultSet.getString("occurred_at")));
        }, runId);
    }
}