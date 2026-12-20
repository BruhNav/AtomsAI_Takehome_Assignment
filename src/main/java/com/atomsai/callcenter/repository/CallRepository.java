package com.atomsai.callcenter.repository;

import com.atomsai.callcenter.model.Call;
import com.atomsai.callcenter.model.CallEndReason;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CallRepository {

    private static final RowMapper<Call> CALL_ROW_MAPPER = (resultSet, rowNumber) ->
            new Call(
                    resultSet.getString("run_id"),
                    resultSet.getString("call_id"),
                    resultSet.getString("caller"),
                    resultSet.getString("queue"),
                    toInstant(resultSet.getString("queued_at")),
                    toInstant(resultSet.getString("answered_at")),
                    toInstant(resultSet.getString("ended_at")),
                    toCallEndReason(resultSet.getString("end_reason")),
                    resultSet.getString("agent_id"));

    private final JdbcTemplate jdbcTemplate;

    public CallRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<Call> findById(String runId, String callId) {
        String sql = """
                SELECT run_id, call_id, caller, queue, queued_at, answered_at,
                       ended_at, end_reason, agent_id
                FROM calls
                WHERE run_id = ? AND call_id = ?
                """;

        return jdbcTemplate.query(sql, resultSet -> resultSet.next()
                ? Optional.of(CALL_ROW_MAPPER.mapRow(resultSet, 0))
                : Optional.empty(), runId, callId);
    }

    public List<Call> findByRunId(String runId) {
        String sql = """
                SELECT run_id, call_id, caller, queue, queued_at, answered_at,
                       ended_at, end_reason, agent_id
                FROM calls
                WHERE run_id = ?
                ORDER BY call_id
                """;

        return jdbcTemplate.query(sql, CALL_ROW_MAPPER, runId);
    }

    public void upsert(Call call) {
        String sql = """
                INSERT INTO calls (
                    run_id, call_id, caller, queue, queued_at, answered_at,
                    ended_at, end_reason, agent_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(run_id, call_id) DO UPDATE SET
                    caller = excluded.caller,
                    queue = excluded.queue,
                    queued_at = excluded.queued_at,
                    answered_at = excluded.answered_at,
                    ended_at = excluded.ended_at,
                    end_reason = excluded.end_reason,
                    agent_id = excluded.agent_id
                """;

        jdbcTemplate.update(
                sql,
                call.runId(),
                call.callId(),
                call.caller(),
                call.queue(),
                toString(call.queuedAt()),
                toString(call.answeredAt()),
                toString(call.endedAt()),
                call.endReason() == null ? null : call.endReason().value(),
                call.agentId());
    }

    private static Instant toInstant(String value) {
        return value == null ? null : Instant.parse(value);
    }

    private static CallEndReason toCallEndReason(String value) {
        if (value == null) {
            return null;
        }
        return CallEndReason.fromValue(value)
                .orElseThrow(() -> new IllegalStateException("Unknown stored call end reason: " + value));
    }

    private static String toString(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}