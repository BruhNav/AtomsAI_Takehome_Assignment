package com.atomsai.callcenter.repository;

import com.atomsai.callcenter.model.Agent;
import com.atomsai.callcenter.model.AgentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AgentRepository {

    private static final RowMapper<Agent> AGENT_ROW_MAPPER = (resultSet, rowNumber) ->
            new Agent(
                    resultSet.getString("run_id"),
                    resultSet.getString("agent_id"),
                    resultSet.getString("name"),
                    toAgentStatus(resultSet.getString("status")),
                    toInstant(resultSet.getString("status_occurred_at")));

    private final JdbcTemplate jdbcTemplate;

    public AgentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<Agent> findById(String runId, String agentId) {
        String sql = """
                SELECT run_id, agent_id, name, status, status_occurred_at
                FROM agents
                WHERE run_id = ? AND agent_id = ?
                """;

        return jdbcTemplate.query(sql, resultSet -> resultSet.next()
                ? Optional.of(AGENT_ROW_MAPPER.mapRow(resultSet, 0))
                : Optional.empty(), runId, agentId);
    }

    public List<Agent> findByRunId(String runId) {
        String sql = """
                SELECT run_id, agent_id, name, status, status_occurred_at
                FROM agents
                WHERE run_id = ?
                ORDER BY agent_id
                """;

        return jdbcTemplate.query(sql, AGENT_ROW_MAPPER, runId);
    }

    public void upsert(Agent agent) {
        String sql = """
                INSERT INTO agents (run_id, agent_id, name, status, status_occurred_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(run_id, agent_id) DO UPDATE SET
                    name = excluded.name,
                    status = excluded.status,
                    status_occurred_at = excluded.status_occurred_at
                """;

        jdbcTemplate.update(
                sql,
                agent.runId(),
                agent.agentId(),
                agent.name(),
                agent.status() == null ? null : agent.status().value(),
                agent.statusOccurredAt() == null ? null : agent.statusOccurredAt().toString());
    }

    private static Instant toInstant(String value) {
        return value == null ? null : Instant.parse(value);
    }

    private static AgentStatus toAgentStatus(String value) {
        if (value == null) {
            return null;
        }
        return AgentStatus.fromValue(value)
                .orElseThrow(() -> new IllegalStateException("Unknown stored agent status: " + value));
    }
}