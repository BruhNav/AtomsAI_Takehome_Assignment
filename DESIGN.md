# Design

## High-Level Design

```text
Simulator / Telephony Vendor
        │
        │ POST /webhooks/calls (raw JSON + X-Signature)
        ▼
┌────────────────────────────────────────────────┐
│ Spring Boot Backend (Java 21, port 3000)       │
│                                                │
│ 1. SignatureValidator (HMAC-SHA256)            │
│    verifies raw byte[] before parsing          │
│                                                │
│ 2. WebhookEventMapper / DTO validation         │
│    400 on bad envelope/fields                  │
│    200 (ignored) on unknown event type         │
│                                                │
│ 3. EventProcessingService (@Transactional)     │
│    - EventRepository.insertIfAbsent()          │
│    - Rebuild Call / Agent projection ordered   │
│      by (occurred_at, event_id)                │
│                                                │
│ 4. StatsService & DashboardController          │
│    - GET /api/stats?run_id=...                 │
│    - GET /api/dashboard?run_id=...             │
└──────────────────────┬─────────────────────────┘
                       │ Spring JDBC
                       ▼
           SQLite (events, calls, agents)
                       ▲
                       │ GET /api/dashboard?run_id=...
                       │ (2s poll, AbortController, cache: no-store)
                       │
           React + Vite Dashboard (port 5173)
```

In production, both the backend container and the frontend static app are deployed on **Railway** (free tier).

## Low-Level Design

### Data Model (`schema.sql`)
- **`events`** (append-only source of truth): `run_id`, `event_id`, `type`, `occurred_at`, `call_id`, `agent_id`, `data` (JSON text), `received_at`. Enforces `UNIQUE (run_id, event_id)` for atomic deduplication.
- **`calls`** (current-state projection): `run_id`, `call_id`, `caller`, `queue`, `queued_at`, `answered_at`, `ended_at`, `end_reason`, `agent_id`. `PRIMARY KEY (run_id, call_id)`.
- **`agents`** (current-state projection): `run_id`, `agent_id`, `name`, `status`, `status_occurred_at`. `PRIMARY KEY (run_id, agent_id)`.

Every table is keyed/scoped by `run_id` so concurrent simulator runs remain isolated.

### Handling Duplicates, Out-of-Order, and Late Events
- **HMAC verification first:** `WebhookController` accepts the raw request body as `byte[]` and verifies `X-Signature: sha256=<hex>` using `MessageDigest.isEqual` (constant-time comparison) *before* Jackson deserializes JSON. Missing or invalid signatures return `401`.
- **Atomic deduplication:** `EventRepository.insertIfAbsent` executes `INSERT OR IGNORE` inside `@Transactional`. If 0 rows are inserted, processing returns `200` immediately without modifying projections.
- **Event-time replay:** Rather than mutating state in arrival order, `EventProcessingService` queries all persisted events for `(run_id, call_id)` or `(run_id, agent_id)` ordered by `occurred_at ASC, event_id ASC` and rebuilds the current projection:
  - Events occurring after a call's terminal `ended_at` remain in `events` for auditability but cannot reopen the call or overwrite its agent/state.
  - An `abandoned` end reason arriving on an already-answered call records `ended_at` without overwriting the answered outcome.
  - Agent status is derived from the latest `agent.status_changed` by `occurred_at`, preserving a previously seen `name` if a later status event omits it.
- **Metrics & simulated "now":** `StatsService` computes `sla_percent` using `wait <= 20.0s` (inclusive) and rounds averages/percentages to 1 decimal place. Waiting call durations on `/api/dashboard` use the run's latest `occurred_at` as simulated "now" (clamped to `>= 0`).

### Frontend Polling & Formatting
The React dashboard polls `GET /api/dashboard?run_id=...` every 2 seconds via `useEffect` + `setInterval`, using `AbortController` to cancel in-flight requests on unmount or `run_id` change, skipping overlapping requests, and tagging responses with `run_id` so stale responses cannot overwrite the active run. Caller IDs are formatted consistently (e.g. `+1 (555) 010-0003`) with monospaced numerals for quick scanning.

## Trade-Offs
1. **Per-entity event replay vs. incremental state mutation:** Replaying all events for a single `(run_id, call_id)` on each webhook costs slightly more SQLite I/O than in-place updates, but reduces out-of-order and late-event bugs and keeps the code straightforward to reason about.
2. **2-second HTTP polling vs. WebSockets/SSE:** Polling is stateless, simple to operate on free-tier hosting, and resilient to brief network blips. The trade-off is up to 2 seconds of UI staleness and extra GET requests.
3. **Java 21 / Spring Boot + SQLite vs. Node.js/Express:** Migrating from the initial Node scaffold to Spring Boot added slightly more boilerplate, but gave stronger type safety, explicit enums/records, clean layered separation, and a codebase I'm much more comfortable extending live.

## What Was Cut, Known Bugs & With Two More Days
- **Cut:** Auth on dashboard read APIs, a run-selector dropdown backed by `GET /api/runs`, WebSocket push updates, and historical charts.
- **Known limitations:**
  - Single SQLite connection (suitable for local/take-home load, not multi-instance writes); on ephemeral container restarts in production, SQLite resets and `schema.sql` re-initializes cleanly.
  - `schema.sql` relies on repository-level insert-only discipline for append-only `events` rather than SQLite triggers (Spring's default script splitter breaks on semicolons inside trigger bodies).
  - Railway free-tier backend services sleep when idle and take a moment to wake on the first request.
- **With two more days:** Add `GET /api/runs` for a live run dropdown, migrate from SQLite to managed Postgres with Flyway migrations, add structured JSON logging/metrics, and add Playwright end-to-end tests for the React polling behavior.