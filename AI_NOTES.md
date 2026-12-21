# AI Notes

## Tools Used
- **GitHub Copilot (VS Code agent):** Used to scaffold the initial Node.js/Express project, migrate to Java 21 / Spring Boot, implement the JDBC repositories, `EventProcessingService`, `WebhookController`, `StatsService`, `DashboardController`, unit/integration tests, and the React/Vite dashboard.
- **Gemini / ChatGPT:** Used to plan the incremental commit sequence, review architecture and edge cases before coding, troubleshoot local Maven/port issues, and draft submission documentation.

## Where the AI Was Wrong or I Overrode It
1. **Pacing & stack choice:** Copilot initially implemented the entire Node.js/Express backend and ran the simulator in one go. I stopped it, asked it to trim back to a minimal scaffold so we could build piece by piece, and then migrated the backend to Java 21 / Spring Boot so the code would be clean and intuitive for me to walk through and modify live.
2. **SQLite triggers & optional `data.name`:**
   - Copilot added SQLite append-only triggers in `schema.sql` that broke Spring's default `;`-based SQL script splitter at startup; they were removed in favor of insert-only repository methods.
   - In the initial DTO proposal, `data.name` was marked required for `agent.status_changed`; I overrode that so valid events without optional metadata aren't rejected.
3. **Edge-case hardening & UI polish:** I explicitly requested guarding against an `abandoned` reason overwriting an already-answered call during replay, hardening React polling against stale/overlapping `run_id` responses (`AbortController` + interval cleanup), and formatting caller phone numbers (`+1 (555) 010-0003`) for readability.
4. **Local troubleshooting:** Clearing a corrupted `~/.m2` cache for `plexus-compiler-api:2.15.0` fixed the Maven build error, and checking the Spring Boot logs caught that Tomcat was listening on port `3000` rather than `8080`.

## Code I Wrote / Rewrote Myself
- I did not manually write or rewrite application source files from scratch—all code was generated via Copilot under my direction and reviewed by me. I manually installed Maven, configured the Railway environment variables and deployment, and ran/verified the local simulator checks (`clean` and `messy`).
