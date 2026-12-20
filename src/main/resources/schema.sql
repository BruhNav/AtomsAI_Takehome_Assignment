CREATE TABLE IF NOT EXISTS events (
    run_id TEXT NOT NULL,
    event_id TEXT NOT NULL,
    type TEXT NOT NULL,
    occurred_at TEXT NOT NULL,
    call_id TEXT,
    agent_id TEXT,
    data TEXT NOT NULL,
    received_at TEXT NOT NULL,
    CONSTRAINT uq_events_run_event UNIQUE (run_id, event_id)
);

CREATE TABLE IF NOT EXISTS calls (
    run_id TEXT NOT NULL,
    call_id TEXT NOT NULL,
    caller TEXT,
    queue TEXT,
    queued_at TEXT,
    answered_at TEXT,
    ended_at TEXT,
    end_reason TEXT,
    agent_id TEXT,
    PRIMARY KEY (run_id, call_id)
);

CREATE TABLE IF NOT EXISTS agents (
    run_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    name TEXT,
    status TEXT,
    status_occurred_at TEXT,
    PRIMARY KEY (run_id, agent_id)
);
