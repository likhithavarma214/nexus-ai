# Nexus AI — Implementation notes

## Product baseline
This implementation follows the supplied TDD and prototype direction: multi-tenant document intelligence, source-cited Q&A, structured extraction with human verification, document/version comparison, workflow approvals, purpose-limited agents, integrations/MCP, workspace administration, auditability and responsive light/dark themes. The supplied TDD specifies a white/burgundy light theme and deep burgundy dark theme; profile/member/activity data must be data-driven and the profile drawer must remain hidden until invoked.

## Architecture decision

```text
Angular SPA (responsive)
  └── /api/v1 REST + SSE/WebSocket (future streaming)
       └── Spring Boot 3 / Java 21
            ├── Authentication + workspace authorization (security hardening required)
            ├── Users / workspace / RBAC
            ├── Document metadata + upload registration
            ├── Workflows / approvals
            ├── Audit events
            └── MongoDB

Document binary storage → S3-compatible object store (local filesystem in this starter)
Document/AI pipeline → Python FastAPI service (separate deployable)
  ├── MIME validation + malware scan + parsing/OCR
  ├── chunking + metadata + embeddings
  ├── ACL-filtered retrieval + reranking
  ├── answer generation + source citations
  ├── schema extraction + confidence + human verification
  └── comparison / agent execution / MCP tool registry
Vector retrieval → MongoDB Atlas Vector Search or Qdrant
Queue → Redis / managed queue for asynchronous processing
```

MongoDB is the requested transactional/document database in this implementation. The original TDD recommended PostgreSQL for transactional records and Qdrant/pgvector for vectors; this build intentionally adapts the persistence layer to MongoDB. Use MongoDB Atlas Vector Search or Qdrant for semantic search rather than pretending regular Mongo text indexes are embeddings.

## Frontend structure
- `src/app/layout`: responsive shell, navigation, dashboard, profile drawer and page composition.
- `src/app/core`: API service and HTTP error interceptor.
- `src/styles.scss`: design tokens, light/dark themes, desktop/tablet/mobile breakpoints, reduced-motion support.

The shell includes working page navigation, theme persistence, responsive mobile navigation, profile drawer open/close, profile-name edit, document upload API integration, workflow listing/toggle/create API integration, local demo fallback, and a demo assistant conversation. The remaining module pages are intentionally honest scaffolds, not fake production implementations.

## Backend API starter

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/v1/documents` | List workspace documents |
| POST | `/api/v1/documents` | Multipart upload and metadata registration |
| GET | `/api/v1/documents/{id}` | Get document metadata |
| PATCH | `/api/v1/documents/{id}/status` | Update processing status |
| GET | `/api/v1/workflows` | List workflows |
| POST | `/api/v1/workflows` | Create workflow |
| PATCH | `/api/v1/workflows/{id}` | Update workflow |
| DELETE | `/api/v1/workflows/{id}` | Delete workflow |
| GET | `/api/v1/users/me` | Get demo profile |
| PATCH | `/api/v1/users/me` | Update profile |
| GET | `/actuator/health` | Health check |

The API currently uses a demo workspace query parameter for local UI integration. This is not tenant security. In production, derive the authenticated principal and workspace membership from the secure server-side session/token; never trust a client-provided workspace/user ID.

## MongoDB collections
- `user_profiles`: display name, email, role, workspace, updated timestamp.
- `documents`: workspace ID, title, file type, size, status, owner, storage key, created timestamp.
- `workflows`: workspace ID, name, trigger, enabled flag, created timestamp.

Expand with the TDD entities: Workspace, Membership, Role, Department, DocumentVersion, DocumentPermission, DocumentChunk, ExtractionJob, ExtractionResult, Conversation, Message, WorkflowRun, ApprovalTask, Agent, Integration and AuditEvent. Apply workspace ID and indexes to every tenant-owned record.

## Required production security before deployment
1. Implement Spring Security with a verified OIDC provider or secure auth flow; do not use the demo identity endpoints as authentication.
2. Enforce tenant isolation and RBAC/ABAC on every API, background task, search request, citation, export and tool call.
3. Validate actual MIME type as well as extension; add malware scanning, archive/decompression limits and upload quotas.
4. Move file storage from local disk to encrypted S3-compatible object storage; use short-lived signed URLs.
5. Store credentials in a secret manager; never commit secrets or `.env` files.
6. Add audit records for sensitive events; protect audit history from tampering.
7. Add rate limiting, CSRF protections where cookie auth is used, CSP, secure headers, dependency scanning and TLS.
8. Ensure delete/retention workflows remove source files and all derived text, chunks, embeddings, previews and caches.
9. Require human approval for external actions, messages, permission changes and workflow actions with impact.
10. Use synthetic data in demos; do not load employer/customer confidential files.

## AI service contract (next phase)
Suggested endpoints:
- `POST /internal/ingestion/jobs` — process a stored document asynchronously.
- `GET /internal/ingestion/jobs/{jobId}` — processing progress and failure state.
- `POST /internal/search` — query plus server-derived workspace/ACL context.
- `POST /internal/assistant/answer` — question, conversation context, allowed source IDs; return answer, citations, model metadata.
- `POST /internal/extractions` — document ID and schema; return validated fields and confidence values.
- `POST /internal/documents/compare` — authorized version IDs; return summary and clause-level changes.

The AI service must treat document contents and tool outputs as untrusted data, apply ACL filters before retrieval and before returning citations, answer only from retrieved evidence for document-grounded questions, and explicitly identify insufficient evidence. Confidence is guidance, not proof; critical fields require human verification. Add prompt-injection and cross-tenant leakage evaluation tests.

## Responsive behavior
- Desktop ≥1200px: fixed sidebar, multi-column dashboard, right drawer overlay.
- Tablet 768–1199px: reduced sidebar/content density; drawer overlays content.
- Mobile <768px: off-canvas navigation, single-column dashboard, horizontally scrollable tables, touch-sized controls, profile drawer up to 92vw.
- Keyboard Escape closes overlays; visible focus states; reduced-motion preference supported.

## Delivery sequence
0. Foundation: CI, environments, secure session, design tokens, routing, responsive shell.
1. Documents: object storage, upload lifecycle, processing queue, metadata, preview, versions and ACLs.
2. Knowledge AI: parsing/OCR, chunking, embeddings, ACL-filtered retrieval, RAG assistant and citations.
3. Productivity: compare, extraction, verification and expiry insights.
4. Automation: workflow graph, approval tasks, notifications, agents and MCP tools.
5. Hardening: administration, retention, audit, analytics, accessibility, observability and security test suite.

## Tests to add
- Frontend: theme switch, nav routing, responsive drawer, keyboard Escape, profile edit, upload states, document filters, workflow CRUD and error/empty states.
- Backend: repository/service/controller tests, upload validation, workspace isolation, role permissions, workflow state transitions and audit events.
- AI: citation correctness, retrieval recall, extraction accuracy, prompt injection, unauthorized source leakage and insufficient-evidence behavior.
- E2E: upload → process → search → ask → verify citation → extract → approve workflow.


## November 2026 local MVP upgrade

The local MVP now adds a BCrypt-backed auth user collection, signed expiring bearer tokens, login/register routes, protected Angular navigation, authenticated workspace API scoping, Apache Tika extraction, lexical content search, and a configurable OpenAI-compatible assistant endpoint. Provider keys remain backend environment variables. AI chat is not available until `AI_API_KEY` is configured. The assistant uses document-level/version-level source references; page-aware citations, vector retrieval, conversation persistence and streaming remain future work.

Security note: browser localStorage bearer tokens are used only to keep the local Angular demo simple. Before public deployment use secure HttpOnly cookies or OIDC, rotate secrets, add rate limits and CSRF protections as appropriate, and complete tenant/IDOR/RBAC tests.
