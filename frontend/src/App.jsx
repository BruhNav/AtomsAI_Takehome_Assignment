import { useEffect, useState } from "react";

const POLL_INTERVAL = 2000;

const metrics = [
  { key: "total_calls", label: "Total calls", tone: "blue" },
  { key: "answered", label: "Answered", tone: "green" },
  { key: "abandoned", label: "Abandoned", tone: "red" },
  { key: "in_progress", label: "In progress", tone: "violet" },
  { key: "waiting", label: "Waiting", tone: "amber" },
  { key: "avg_wait_seconds", label: "Avg. wait", suffix: " sec", tone: "slate" },
  { key: "sla_percent", label: "SLA", suffix: "%", tone: "teal" },
];

const agentStatusStyles = {
  available: "bg-emerald-50 text-emerald-700 ring-emerald-600/15",
  on_call: "bg-blue-50 text-blue-700 ring-blue-600/15",
  break: "bg-amber-50 text-amber-700 ring-amber-600/15",
  offline: "bg-slate-100 text-slate-600 ring-slate-500/15",
};

function getRunIdFromUrl() {
  return new URLSearchParams(window.location.search).get("run_id") ?? "";
}

function formatWait(seconds) {
  if (seconds == null) return "—";
  const minutes = Math.floor(seconds / 60);
  const remainder = seconds % 60;
  return minutes ? `${minutes}m ${remainder}s` : `${remainder}s`;
}

function formatTime(value) {
  if (!value) return "—";
  return new Date(value).toLocaleTimeString([], {
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

function formatPhoneNumber(phone) {
  const nanpNumber = phone.match(/^\+1(\d{3})(\d{3})(\d{4})$/);
  return nanpNumber
    ? `+1 (${nanpNumber[1]}) ${nanpNumber[2]}-${nanpNumber[3]}`
    : phone;
}

function titleCase(value) {
  if (!value) return "Unknown";
  return value.replaceAll("_", " ");
}

function App() {
  const [runInput, setRunInput] = useState(getRunIdFromUrl);
  const [activeRunId, setActiveRunId] = useState(getRunIdFromUrl);
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(Boolean(getRunIdFromUrl()));
  const [error, setError] = useState(null);
  const [lastUpdated, setLastUpdated] = useState(null);

  useEffect(() => {
    function syncRunFromUrl() {
      const runId = getRunIdFromUrl();
      setRunInput(runId);
      setActiveRunId(runId);
    }

    window.addEventListener("popstate", syncRunFromUrl);
    return () => window.removeEventListener("popstate", syncRunFromUrl);
  }, []);

  useEffect(() => {
    if (!activeRunId) {
      setDashboard(null);
      setLoading(false);
      setError(null);
      setLastUpdated(null);
      return undefined;
    }

    let cancelled = false;
    let requestInFlight = false;
    const controller = new AbortController();
    setDashboard(null);
    setLoading(true);
    setError(null);
    setLastUpdated(null);

    async function poll() {
      if (cancelled || requestInFlight) return;
      requestInFlight = true;

      try {
        const query = new URLSearchParams({ run_id: activeRunId });
        const response = await fetch(`/api/dashboard?${query}`, {
          signal: controller.signal,
          headers: { Accept: "application/json" },
        });
        if (!response.ok) {
          const message = response.status === 400
            ? "The run ID was rejected. Check it and try again."
            : `Dashboard request failed (${response.status}).`;
          throw new Error(message);
        }

        const result = await response.json();
        if (result.run_id !== activeRunId) {
          throw new Error("The dashboard returned data for a different run.");
        }
        if (!cancelled) {
          setDashboard({ runId: activeRunId, data: result });
          setError(null);
          setLastUpdated({ runId: activeRunId, at: new Date() });
          setLoading(false);
        }
      } catch (requestError) {
        if (!cancelled && requestError.name !== "AbortError") {
          setError({
            runId: activeRunId,
            message: requestError.message || "Could not load dashboard data.",
          });
          setLoading(false);
        }
      } finally {
        requestInFlight = false;
      }
    }

    poll();
    const timer = window.setInterval(poll, POLL_INTERVAL);
    return () => {
      cancelled = true;
      controller.abort();
      window.clearInterval(timer);
    };
  }, [activeRunId]);

  function chooseRun(event) {
    event.preventDefault();
    const nextRunId = runInput.trim();
    if (!nextRunId) {
      setRunInput("");
      setActiveRunId("");
      window.history.pushState({}, "", window.location.pathname);
      return;
    }

    const nextUrl = new URL(window.location.href);
    nextUrl.searchParams.set("run_id", nextRunId);
    window.history.pushState({}, "", `${nextUrl.pathname}${nextUrl.search}${nextUrl.hash}`);
    setRunInput(nextRunId);
    setActiveRunId(nextRunId);
  }

  const currentDashboard =
    dashboard?.runId === activeRunId ? dashboard.data : null;
  const currentError =
    error?.runId === activeRunId ? error.message : "";
  const currentLastUpdated =
    lastUpdated?.runId === activeRunId ? lastUpdated.at : null;
  const isLoading =
    loading || (Boolean(activeRunId) && !currentDashboard && !currentError);
  const stats = currentDashboard?.stats;

  return (
    <main className="min-h-screen bg-slate-50 text-slate-900">
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <header className="mb-8 flex flex-col gap-6 border-b border-slate-200 pb-7 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <div className="mb-2 flex items-center gap-2 text-sm font-semibold uppercase tracking-[0.16em] text-blue-700">
              <span className="inline-block size-2 rounded-full bg-blue-600" />
              Operations
            </div>
            <h1 className="text-3xl font-semibold tracking-tight text-slate-950 sm:text-4xl">
              Call center
            </h1>
            <p className="mt-2 text-sm text-slate-500">
              Live queue, agent availability, and service performance.
            </p>
          </div>

          <form onSubmit={chooseRun} className="flex w-full flex-col gap-2 sm:w-auto">
            <label htmlFor="run-id" className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Simulator run
            </label>
            <div className="flex gap-2">
              <input
                id="run-id"
                value={runInput}
                onChange={(event) => setRunInput(event.target.value)}
                placeholder="Enter run ID"
                className="min-w-0 flex-1 rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm shadow-sm outline-none transition focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10 sm:w-72"
              />
              <button
                type="submit"
                className="rounded-lg bg-blue-700 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-blue-800 focus:outline-none focus:ring-4 focus:ring-blue-500/20"
              >
                View run
              </button>
            </div>
          </form>
        </header>

        {activeRunId ? (
          <>
            <div className="mb-5 flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm text-slate-500">
                Run <span className="font-mono font-medium text-slate-700">{activeRunId}</span>
              </p>
              <div className="flex items-center gap-2 text-xs text-slate-500" aria-live="polite">
                <span className={`size-2 rounded-full ${currentError ? "bg-rose-500" : "bg-emerald-500"}`} />
                {currentError ? "Connection issue" : currentLastUpdated ? `Updated ${formatTime(currentLastUpdated)}` : "Connecting"}
                <span className="text-slate-300">·</span>
                Refreshes every 2 seconds
              </div>
            </div>

            {currentError && (
              <div role="alert" className="mb-5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
                {currentError}
                {!currentDashboard && <span className="ml-1">Retrying automatically.</span>}
              </div>
            )}

            {isLoading && !currentDashboard ? (
              <section className="rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm" aria-live="polite">
                <div className="mx-auto mb-3 size-6 animate-spin rounded-full border-2 border-blue-200 border-t-blue-700" />
                <p className="text-sm font-medium text-slate-700">Loading dashboard…</p>
              </section>
            ) : currentDashboard ? (
              <>
                <section aria-label="Key performance indicators" className="mb-6 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-7">
                  {metrics.map((metric) => (
                    <MetricCard key={metric.key} metric={metric} value={stats?.[metric.key] ?? 0} />
                  ))}
                </section>

                <div className="grid gap-6 xl:grid-cols-[1.35fr_0.85fr]">
                  <section className="panel">
                    <SectionHeading
                      title="Waiting calls"
                      count={currentDashboard.waiting_calls?.length ?? 0}
                      note="Sorted by queue time"
                    />
                    {currentDashboard.waiting_calls?.length ? (
                      <div className="overflow-x-auto">
                        <table className="data-table">
                          <thead>
                            <tr>
                              <th>Call ID</th>
                              <th>From</th>
                              <th>Queue</th>
                              <th className="text-right">Wait</th>
                            </tr>
                          </thead>
                          <tbody>
                            {currentDashboard.waiting_calls.map((call) => (
                              <tr key={call.call_id}>
                                <td className="font-mono text-xs text-slate-600">{call.call_id}</td>
                                <td><PhoneNumber value={call.caller} /></td>
                                <td>{call.queue || "—"}</td>
                                <td className="text-right font-semibold tabular-nums text-amber-700">
                                  {formatWait(call.wait_seconds)}
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    ) : (
                      <EmptyState title="No calls waiting" detail="New queue activity will appear here." />
                    )}
                  </section>

                  <section className="panel">
                    <SectionHeading
                      title="Agents"
                      count={currentDashboard.agents?.length ?? 0}
                      note="Current status"
                    />
                    {currentDashboard.agents?.length ? (
                      <div className="divide-y divide-slate-100">
                        {currentDashboard.agents.map((agent) => (
                          <div key={agent.agent_id} className="flex items-center justify-between gap-3 py-3 first:pt-0 last:pb-0">
                            <div className="min-w-0">
                              <p className="truncate text-sm font-semibold text-slate-800">
                                {agent.name || agent.agent_id}
                              </p>
                              <p className="mt-0.5 truncate font-mono text-xs text-slate-400">{agent.agent_id}</p>
                            </div>
                            <span className={`status-badge ${agentStatusStyles[agent.status] ?? agentStatusStyles.offline}`}>
                              {titleCase(agent.status)}
                            </span>
                          </div>
                        ))}
                      </div>
                    ) : (
                      <EmptyState title="No agents yet" detail="Agent status updates will appear here." />
                    )}
                  </section>

                  <section className="panel xl:col-span-2">
                    <SectionHeading
                      title="Recent calls"
                      count={currentDashboard.recent_calls?.length ?? 0}
                      note="Latest activity"
                    />
                    {currentDashboard.recent_calls?.length ? (
                      <div className="overflow-x-auto">
                        <table className="data-table">
                          <thead>
                            <tr>
                              <th>Call ID</th>
                              <th>From</th>
                              <th>Queue</th>
                              <th>Agent</th>
                              <th>Last activity</th>
                              <th>Outcome</th>
                            </tr>
                          </thead>
                          <tbody>
                            {currentDashboard.recent_calls.slice(0, 10).map((call) => (
                              <tr key={call.call_id}>
                                <td className="font-mono text-xs text-slate-600">{call.call_id}</td>
                                <td><PhoneNumber value={call.caller} /></td>
                                <td>{call.queue || "—"}</td>
                                <td className="font-mono text-xs">{call.agent_id || "—"}</td>
                                <td className="tabular-nums">{formatTime(call.ended_at || call.answered_at || call.queued_at)}</td>
                                <td><OutcomeBadge outcome={call.outcome} /></td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    ) : (
                      <EmptyState title="No recent calls" detail="Calls will appear here as activity comes in." />
                    )}
                  </section>
                </div>
              </>
            ) : currentError ? null : (
              <section className="rounded-2xl border border-slate-200 bg-white p-10 text-center shadow-sm">
                <p className="text-sm font-semibold text-slate-800">No dashboard data yet</p>
                <p className="mt-1 text-sm text-slate-500">The dashboard will update when the run has activity.</p>
              </section>
            )}
          </>
        ) : (
          <section className="rounded-2xl border border-dashed border-slate-300 bg-white px-6 py-16 text-center">
            <div className="mx-auto mb-4 flex size-12 items-center justify-center rounded-xl bg-blue-50 text-blue-700">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="size-6" aria-hidden="true">
                <path strokeLinecap="round" strokeLinejoin="round" d="M4 19V5m0 14h16M8 15v-4m4 4V7m4 8v-6m4 6V9" />
              </svg>
            </div>
            <h2 className="text-base font-semibold text-slate-900">Choose a simulator run</h2>
            <p className="mt-1 text-sm text-slate-500">Enter a run ID above to load its live dashboard.</p>
          </section>
        )}

        <footer className="mt-8 border-t border-slate-200 pt-4 text-xs text-slate-400">
          {currentDashboard?.as_of ? `Simulated time: ${formatTime(currentDashboard.as_of)}` : "Call Center Dashboard"}
        </footer>
      </div>
    </main>
  );
}

function MetricCard({ metric, value }) {
  const toneStyles = {
    blue: "border-t-blue-500",
    green: "border-t-emerald-500",
    red: "border-t-rose-500",
    violet: "border-t-violet-500",
    amber: "border-t-amber-500",
    slate: "border-t-slate-400",
    teal: "border-t-teal-500",
  };
  const formattedValue = metric.suffix === " sec"
    ? Number(value).toFixed(1)
    : metric.suffix === "%"
      ? Number(value).toFixed(1)
      : value;

  return (
    <article className={`rounded-xl border border-slate-200 border-t-[3px] bg-white p-4 shadow-sm ${toneStyles[metric.tone]}`}>
      <p className="text-xs font-medium text-slate-500">{metric.label}</p>
      <p className="mt-2 text-2xl font-semibold tracking-tight text-slate-950 tabular-nums">
        {formattedValue}
        {metric.suffix && <span className="ml-1 text-sm font-medium text-slate-400">{metric.suffix.trim()}</span>}
      </p>
    </article>
  );
}

function SectionHeading({ title, count, note }) {
  return (
    <div className="mb-4 flex items-start justify-between gap-3">
      <div>
        <h2 className="text-base font-semibold text-slate-900">{title}</h2>
        <p className="mt-0.5 text-xs text-slate-500">{note}</p>
      </div>
      <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold tabular-nums text-slate-600">
        {count}
      </span>
    </div>
  );
}

function EmptyState({ title, detail }) {
  return (
    <div className="rounded-lg bg-slate-50 px-4 py-8 text-center">
      <p className="text-sm font-medium text-slate-700">{title}</p>
      <p className="mt-1 text-xs text-slate-500">{detail}</p>
    </div>
  );
}

function PhoneNumber({ value }) {
  if (!value) return <span className="text-slate-400">—</span>;

  return (
    <span
      aria-label={`Caller phone number ${formatPhoneNumber(value)}`}
      className="inline-flex min-w-40 items-center gap-2 whitespace-nowrap rounded-md bg-slate-50 px-2.5 py-1.5 font-mono text-xs font-medium tabular-nums text-slate-700 ring-1 ring-inset ring-slate-200"
    >
      <svg
        viewBox="0 0 20 20"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        className="size-3.5 shrink-0 text-slate-400"
        aria-hidden="true"
      >
        <path
          strokeLinecap="round"
          strokeLinejoin="round"
          d="M6.2 2.8h1.6c.5 0 .9.3 1 .8l.6 2.5c.1.4-.1.8-.5 1l-1.1.7a9 9 0 0 0 4.4 4.4l.7-1.1c.2-.4.6-.6 1-.5l2.5.6c.5.1.8.5.8 1v1.6c0 .6-.4 1-1 1C8 14.8 3.2 10 3.2 4.8c0-.6.4-1 1-1h2Z"
        />
      </svg>
      {formatPhoneNumber(value)}
    </span>
  );
}

function OutcomeBadge({ outcome }) {
  const styles = {
    waiting: "bg-amber-50 text-amber-700",
    in_progress: "bg-blue-50 text-blue-700",
    completed: "bg-emerald-50 text-emerald-700",
    abandoned: "bg-rose-50 text-rose-700",
  };
  return (
    <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${styles[outcome] ?? "bg-slate-100 text-slate-600"}`}>
      {titleCase(outcome)}
    </span>
  );
}

export default App;
