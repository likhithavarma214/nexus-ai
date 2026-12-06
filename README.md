# Nexus AI — Enterprise Document Intelligence Workspace (local development)

Angular 19 + Spring Boot 3.4 + MongoDB, with an OpenAI-compatible LLM (Ollama by default) for the assistant. White/burgundy and dark burgundy themes.

## Quick start (Windows)

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-dev.ps1   # MongoDB + API (:8081) + Angular (:4200)
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1  # optional health/route check
powershell -ExecutionPolicy Bypass -File scripts\stop-dev.ps1    # stop API + Angular
```

The start script finds JDK 21 and Maven automatically (the build targets Java 21 — if your default `java` is newer, that is fine). Open <http://localhost:4200> and sign in with the seeded account:

- Email: `admin@nexus.ai` · Password: `Nexus@12345` (change or remove before sharing the environment)

Logs: `backend.log`, `frontend.log` in the project root.

## What works in this build

| Module | Status |
|---|---|
| **Auth** | Login, registration, 12-hour signed bearer tokens, BCrypt passwords, session-expiry redirect, profile edit |
| **Overview** | Live document / AI-query / workflow / approval metrics, 30-day activity chart, recent activity, approval queue |
| **Documents** | Upload (drag & drop), Tika text extraction, preview (PDF/TXT/CSV/images), download, rename, delete, version history, access levels (Private / Workspace / Restricted), AI summary |
| **AI Assistant** | Passage-level retrieval (BM25) → only the best passages go to the LLM → answer with numbered source citations. Scope answers to chosen documents, conversation kept per session, falls back to showing the matching passages if the model is down |
| **Knowledge Search** | Ranked passage search with highlighting and file-type filter |
| **Document Compare** | Clause-by-clause diff with word-level highlights, similarity score, changed dates/amounts/durations, optional AI summary |
| **Data Extraction** | Rule-based field extraction (labelled values, dates, amounts, durations, parties, emails) with confidence scores; edit, verify, export JSON/CSV |
| **Workflows** | Trigger → AI step (extract / summarize / classify) → condition → human approval → notification. Runs automatically on upload or manually; every run is stored step by step |
| **Approvals** | Pending queue with approve/reject + comment; completes the workflow run; counts feed the dashboard |
| **AI Agents** | Configurable agents (summarize / extract / classify / answer) with instructions and approved tools; async runs with step history |
| **Integrations & MCP** | Real MCP server (`POST /api/v1/mcp`, JSON-RPC: `initialize`, `tools/list`, `tools/call`) exposing 6 permission-scoped tools, with a try-it panel. Slack incoming-webhook connector (sends a real test message). |
| **Administration** | Members & roles, add member (temporary password), enable/disable, audit log with actors, security posture |

### Honest limits

- **SharePoint and Google Drive** show as *Needs setup*: they need OAuth app credentials, so they are not faked.
- **Slack** works once an admin pastes a real incoming-webhook URL (the connect step posts a test message and fails if Slack rejects it).
- **Extraction** is rule-based (regex + clause heuristics), not an LLM or layout model. It is good for invoices/contracts with labelled values; always review low-confidence fields.
- **Search/RAG is lexical (BM25)**, not vector/semantic. No Qdrant, no OCR: scanned images have no readable text and are marked *Review*.
- **Citations** are passage-level, not page-level.
- A small local model (llama3.2:3b on CPU) answers in ~10–60 s and is less accurate than a hosted model; point `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` at a stronger one for better answers.
- Not included: SSO/OIDC, password-reset e-mail, refresh-token rotation, rate limiting, durable job queue (runs are in-process threads), HttpOnly cookie sessions. The bearer token lives in `localStorage` for development convenience.
- Role changes take effect at the member's next sign-in (the role is embedded in the token).

## Requirements

- Java 21, Maven 3.9+
- Node.js 20.19+ and npm
- Docker Desktop (MongoDB)
- An LLM endpoint: Ollama (default, `llama3.2:3b` at `http://localhost:11434/v1`) or any OpenAI-compatible API

## Manual start

```powershell
docker compose up -d mongo

cd backend
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"   # your JDK 21 path
$env:PATH = "$env:JAVA_HOME\bin;C:\Tools\apache-maven-3.10.1\bin;$env:PATH"
$env:PORT = "8081"
# optional overrides
$env:AI_BASE_URL = "http://localhost:11434/v1"; $env:AI_API_KEY = "ollama"; $env:AI_MODEL = "llama3.2:3b"
$env:JWT_SECRET = "replace-this-with-a-long-random-secret"
mvn spring-boot:run

cd ..\frontend
npm install
npm start
```

API: `http://localhost:8081/api/v1` · health: `http://localhost:8081/actuator/health`

## AI configuration

The backend reads `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL` (see `backend/src/main/resources/application.yml`; `.env.example` lists all variables). The key is only read by Spring Boot — never put it in Angular files. At startup the backend warms the model so the first question is not a cold start.

For each question the backend ranks passages (≈700 characters each) across the documents the user may read, sends the top 5 plus the last few chat turns, and instructs the model to answer only from them and to treat passage text as untrusted. Review your provider's data-retention terms before sending sensitive documents to a third-party model.

## Tests

```powershell
cd backend; mvn test          # diff / extraction / retrieval logic + dashboard
cd frontend; npx ng build     # strict template type-check
```

## Security notes

- Workspace identity comes from the signed token, never from request bodies.
- Private/Restricted documents are filtered in lists, search, assistant retrieval, compare, extraction, agents and MCP tools.
- Only a document's owner or an administrator can change access or delete it; admin/integration endpoints require the administrator role.
- Rotate `JWT_SECRET`, change the seeded password and put the API behind HTTPS before any shared deployment.
