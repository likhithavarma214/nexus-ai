# Nexus AI route and API smoke test

## Authentication

Open `/login` and sign in using the development account documented in the root README. Confirm that `/overview` is protected when signed out, login succeeds, registration creates a separate workspace, and Sign out clears the browser token and returns to Login. This local MVP stores bearer tokens in localStorage; replace this with secure cookies/OIDC before public deployment.

## Angular route matrix

Start Angular with `npm start`, then open each URL and confirm the left navigation highlights the matching item and the correct page heading/content appears.

| Module | URL | Current behavior |
|---|---|---|
| Overview | `/overview` | Live MongoDB-backed dashboard, including persisted assistant query count |
| Documents | `/documents` | Authenticated MongoDB document list/upload, Tika text extraction status, preview/download, rename/delete/version/access metadata |
| AI Assistant | `/assistant` | OpenAI-compatible chat endpoint; requires backend `AI_API_KEY`; bounded document excerpts and document/version source references |
| Knowledge Search | `/knowledge-search` | Authenticated lexical search over Tika-extracted document text with excerpts |
| Document Compare | `/compare` | Module scaffold; comparison engine not connected |
| Data Extraction | `/extraction` | Module scaffold; schema extraction/verification pipeline not connected |
| Workflows | `/workflows` | MongoDB-backed workflow list/create/toggle, workspace-scoped |
| AI Agents | `/agents` | Module scaffold; agent runtime/tool permissions not connected |
| Integrations & MCP | `/integrations` | Module scaffold; connector registry and MCP calls not connected |
| Administration | `/administration` | Administration scaffold; full member/RBAC/policy APIs not connected |

For every route, test direct navigation, browser refresh, desktop width, tablet width, mobile width and both burgundy themes. Also verify theme toggle, profile drawer open/close, Escape close, mobile sidebar open/close, sign out and invalid/expired token behavior.

## Automated local smoke test

Keep MongoDB, Spring Boot and Angular running. From the project root:

```powershell
.\scripts\smoke-test.ps1
```

The script checks actuator health, performs a demo login, calls the authenticated overview/documents/workflows/search APIs and checks SPA fallback responses for each route. HTTP 200 verifies that Angular serves the route; it does not replace visual interaction testing.

## Data and AI notes

- Overview totals, document status counts, storage use, recent documents, persisted activity and the 30-day trend come from MongoDB records.
- Assistant query counts are counted from persisted activity events. Pending approvals remain zero because approval-task persistence is not implemented.
- Uploads are stored on local disk for development. Apache Tika extracts text synchronously at upload; readable documents are marked Indexed and files with no extractable text are marked Review. OCR for scanned image/PDF content is not included.
- Knowledge Search is lexical text matching, not vector/semantic search. AI context is bounded to a maximum of 12 readable documents with excerpts. Citations currently reference document/version, not page/section.
- AI keys must stay in backend environment variables. If no provider key is configured, the assistant returns a clear 503 setup message rather than fabricated model output.
