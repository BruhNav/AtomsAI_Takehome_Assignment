package com.atomsai.callcenter.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class SQLiteConnectionTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void connectsToConfiguredSqliteDatabase() {
        String version = jdbcTemplate.queryForObject("SELECT sqlite_version()", String.class);
        Integer foreignKeysEnabled =
                jdbcTemplate.queryForObject("PRAGMA foreign_keys", Integer.class);

        assertNotNull(version);
        assertEquals(1, foreignKeysEnabled);
    }

    @Test
    @Transactional
    void createsEventsTableWithDeduplicationConstraint() {
        String insertSql = """
                INSERT INTO events (
                    run_id, event_id, type, occurred_at, call_id, agent_id, data, received_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        Object[] event = {
            "run-1", "event-1", "call.queued", "2026-01-15T23:50:00.000Z",
            "call-1", null, "{}", "2026-01-15T23:50:01.000Z"
        };

        assertEquals(1, jdbcTemplate.update(insertSql, event));
        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(insertSql, event));
    }

    @Test
    @Transactional
    void createsCurrentStateTablesWithRunScopedPrimaryKeys() {
        assertCompositePrimaryKey("calls", "call_id");
        assertCompositePrimaryKey("agents", "agent_id");
    }

    private void assertCompositePrimaryKey(String table, String entityIdColumn) {
        var columns = jdbcTemplate.queryForList(
                "PRAGMA table_info(" + table + ")");

        assertEquals(2L, columns.stream()
                .filter(column -> ((Number) column.get("pk")).intValue() > 0)
                .count());
        assertEquals(
                List.of("run_id", entityIdColumn),
                columns.stream()
                        .filter(column -> ((Number) column.get("pk")).intValue() > 0)
                        .sorted(Comparator.comparingInt(
                                column -> ((Number) column.get("pk")).intValue()))
                        .map(column -> (String) column.get("name"))
                        .toList());
    }
}
