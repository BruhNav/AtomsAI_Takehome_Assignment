Live Call Center Dashboard

Ingests signed telephony webhooks, maintains per-run call and agent projections in SQLite (handling duplicates, out-of-order deliveries, and late events), and serves a live-polling React dashboard.

Live Deployment (Railway)

Live Dashboard: https://frontend-production-dd92b467.up.railway.app/?run_id=open_calls-1-mxwq8rym

Webhook Endpoint: https://atomsaitakehomeassignment-production.up.railway.app/webhooks/calls

Stats API: https://atomsaitakehomeassignment-production.up.railway.app/api/stats?run_id=<run_id>

Health Check: https://atomsaitakehomeassignment-production.up.railway.app/health

(Hosted on Railway's free tier; container services may sleep after a few minutes of inactivity and take a moment to wake on the first request.)

Prerequisites

Java 21 (Eclipse Temurin / OpenJDK 21)

Maven 3.9+

Node.js 22+ (or Node 20+) and npm

Setup & Start (Local)

Clone the repository and copy the sample env file:

git clone https://github.com/BruhNav/AtomsAI_Takehome_Assignment.git
cd AtomsAI_Takehome_Assignment
cp .env.example .env


Start the Spring Boot backend (port 3000, auto-creates local SQLite at ./data/call-center.db):

export WEBHOOK_SECRET=test-secret
mvn spring-boot:run


In a second terminal, start the React/Vite dashboard:

cd frontend && npm install && npm run dev


Run the simulator against the local backend:

node simulator/sim.mjs --url http://localhost:3000/webhooks/calls --secret test-secret --pack clean
node simulator/sim.mjs --url http://localhost:3000/webhooks/calls --secret test-secret --pack messy


Environment Variables

See .env.example:

WEBHOOK_SECRET — HMAC-SHA256 secret used to verify the X-Signature header on POST /webhooks/calls (required; no hardcoded default).

DATABASE_URL (optional) — JDBC SQLite URL (defaults to jdbc:sqlite:./data/call-center.db).

VITE_API_BASE_URL (optional, frontend) — Base URL for API requests in production builds (defaults to relative /api, proxied to http://localhost:3000 in Vite dev mode).

Local URLs

Health check: http://localhost:3000/health

Webhook endpoint: http://localhost:3000/webhooks/calls

Stats API: http://localhost:3000/api/stats?run_id=<run_id>

Dashboard API: http://localhost:3000/api/dashboard?run_id=<run_id>

Frontend UI: http://localhost:5173/?run_id=<run_id>

Running Tests

Backend (JUnit / Spring Boot — 32 tests):

mvn test


Frontend production build:

cd frontend && npm run build


Simulator Verification

Both clean (5/5) and messy (5/5) packs passed locally with 0 retries and 0 delivery problems (10/10 total).

Time Spent

~4-5 hours total (includes initial Node.js scaffold, migration to Java 21 / Spring Boot, SQLite/JDBC layer, simulator verification, React polling dashboard, Railway deployment, and documentation).