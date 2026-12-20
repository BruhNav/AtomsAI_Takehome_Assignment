package com.atomsai.callcenter.repository;

import com.atomsai.callcenter.model.CallEvent;
import com.atomsai.callcenter.model.EventType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class EventRepository {

    private static final TypeReference<Map<String, Object>> EVENT_DATA_TYPE =
            new TypeReference<>() {};

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final RowMapper<CallEvent> callEventRowMapper;

    public EventRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.callEventRowMapper = this::mapCallEvent;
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

        if (inserted == 1) {
            return true;
        }

        Integer duplicate = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM events WHERE run_id = ? AND event_id = ?)",
                Integer.class,
                event.runId(),
                event.eventId());
        if (Integer.valueOf(1).equals(duplicate)) {
            return false;
        }

        throw new IllegalStateException("Event insert was ignored without a duplicate event key");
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

    public List<CallEvent> findByRunAndCall(String runId, String callId) {
        String sql = """
                SELECT run_id, event_id, type, occurred_at, call_id, agent_id, data, received_at
                FROM events
                WHERE run_id = ? AND call_id = ?
                ORDER BY julianday(occurred_at), event_id
                """;

        return jdbcTemplate.query(sql, callEventRowMapper, runId, callId);
    }

    public List<CallEvent> findByRunAndAgent(String runId, String agentId) {
        String sql = """
                SELECT run_id, event_id, type, occurred_at, call_id, agent_id, data, received_at
                FROM events
                WHERE run_id = ? AND agent_id = ?
                ORDER BY julianday(occurred_at), event_id
                """;

        return jdbcTemplate.query(sql, callEventRowMapper, runId, agentId);
    }

    private CallEvent mapCallEvent(ResultSet resultSet, int rowNumber) throws SQLException {
        String storedType = resultSet.getString("type");
        EventType eventType = EventType.fromValue(storedType)
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown stored event type: " + storedType));
        try {
            return new CallEvent(
                    resultSet.getString("run_id"),
                    resultSet.getString("event_id"),
                    eventType,
                    Instant.parse(resultSet.getString("occurred_at")),
                    resultSet.getString("call_id"),
                    resultSet.getString("agent_id"),
                    objectMapper.readValue(resultSet.getString("data"), EVENT_DATA_TYPE),
                    Instant.parse(resultSet.getString("received_at")));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize stored call event data", exception);
        }
    }
}