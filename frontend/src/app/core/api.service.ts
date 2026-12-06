import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_BASE } from './env';

export interface NexusDocument {
  id: string; title: string; fileType: string; sizeBytes: number; status: string;
  ownerName: string; createdAt: string; accessLevel?: string; allowedRoles?: string[]; versionNumber?: number;
}
export interface DocumentVersion { id: string; title: string; fileType: string; sizeBytes: number; versionNumber: number; createdAt: string; current: boolean; }
export interface Workflow {
  id: string; name: string; trigger: string; enabled: boolean;
  action?: string; requireApproval?: boolean; runCount?: number; lastRunAt?: string | null;
}
export interface WorkflowStep { name: string; status: string; detail: string; }
export interface WorkflowRun {
  id: string; workflowId: string; workflowName: string; documentId: string; documentTitle: string;
  status: string; triggeredBy: string; steps: WorkflowStep[]; startedAt: string; finishedAt?: string | null;
}
export interface Approval {
  id: string; title: string; summary: string; workflowName: string; documentId: string; documentTitle: string;
  status: 'Pending' | 'Approved' | 'Rejected'; requestedBy: string; decidedBy?: string; comment?: string;
  createdAt: string; decidedAt?: string;
}
export interface ActivityItem { id: string; title: string; detail: string; type: string; actor?: string; createdAt: string; }
export interface DailyActivity { date: string; documentsProcessed: number; aiQueries: number; }
export interface SearchResult { documentId: string; title: string; fileType: string; status: string; excerpt: string; score: number; versionNumber: number; terms: string[]; }
export interface ChatCitation { ref: number; documentId: string; title: string; version: number; excerpt: string; }
export interface ChatResponse { answer: string; citations: ChatCitation[]; model: string; grounded: boolean; mode: string; elapsedMs: number; }
export interface OverviewData {
  totalDocuments: number; indexedDocuments: number; processingDocuments: number; reviewDocuments: number;
  totalWorkflows: number; activeWorkflows: number; pendingApprovals: number; aiQueriesThisMonth: number;
  storageBytesUsed: number; storageQuotaBytes: number; recentDocuments: NexusDocument[];
  recentActivities: ActivityItem[]; documentActivity: DailyActivity[]; generatedAt: string;
}

export interface DiffPart { text: string; changed: boolean; }
export interface DiffChange {
  type: 'same' | 'added' | 'removed' | 'changed'; leftText: string | null; rightText: string | null;
  leftParts: DiffPart[]; rightParts: DiffPart[]; leftLine: number; rightLine: number; label: string | null;
}
export interface KeyDifference { clause: string; category: string; left: string | null; right: string | null; kind: string; }
export interface CompareResult {
  left: { id: string; title: string; version: number; fileType: string };
  right: { id: string; title: string; version: number; fileType: string };
  similarity: number; added: number; removed: number; changed: number; unchanged: number;
  changes: DiffChange[]; keyDifferences: KeyDifference[]; summary: string; summaryMode: string;
}

export interface ExtractedField { key: string; label: string; value: string; confidence: number; source: string; }
export interface ExtractionRecord {
  id: string; documentId: string; documentTitle: string; documentVersion: number; docType: string;
  typeConfidence: number; fields: ExtractedField[]; status: 'Needs review' | 'Verified'; reviewedBy?: string; updatedAt: string;
}

export interface Agent {
  id: string; name: string; description: string; task: 'summarize' | 'extract' | 'classify' | 'answer';
  instructions: string; tools: string[]; enabled: boolean;
}
export interface AgentRun {
  id: string; agentId: string; agentName: string; task: string; input: string; status: 'Running' | 'Completed' | 'Failed';
  output?: string; steps: string[]; triggeredBy: string; startedAt: string; durationMs: number;
}

export interface Connector { id: string; name: string; description: string; status: string; detail: string | null; connectedAt: string | null; configurable: boolean; }
export interface ToolDef { name: string; description: string; inputSchema: { properties: Record<string, { description: string }>; required: string[] }; }
export interface IntegrationsOverview {
  connectors: Connector[];
  mcp: { endpoint: string; protocol: string; tools: ToolDef[] };
  ai: { provider: string; model: string; configured: boolean; reachable: boolean };
}

export interface Member { id: string; name: string; role: string; email?: string; enabled?: boolean; createdAt?: string; }
export interface AdminOverview {
  members: Member[]; roles: string[]; documents: number; storageBytes: number; storageQuotaBytes: number;
  privateDocuments: number; restrictedDocuments: number; aiModel: string; aiConfigured: boolean; aiReachable: boolean;
}
export interface AuditRow { id: string; title: string; detail: string; type: string; actor: string; createdAt: string; }
export interface SessionUser { id: string; email: string; name: string; role: string; workspaceId: string; }

@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);
  private readonly base = API_BASE;

  // search & assistant
  search(q: string, type = ''): Observable<SearchResult[]> {
    return this.http.get<SearchResult[]>(`${this.base}/search`, { params: type && type !== 'All' ? { q, type } : { q } });
  }
  chat(message: string, history: { role: string; content: string }[], documentIds: string[] = []): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(`${this.base}/assistant/chat`, { message, history, documentIds });
  }
  assistantStatus(): Observable<{ configured: boolean; model: string; reachable: boolean }> {
    return this.http.get<{ configured: boolean; model: string; reachable: boolean }>(`${this.base}/assistant/status`);
  }

  // dashboard & documents
  overview(): Observable<OverviewData> { return this.http.get<OverviewData>(`${this.base}/dashboard/overview`); }
  documents(): Observable<NexusDocument[]> { return this.http.get<NexusDocument[]>(`${this.base}/documents`); }
  upload(file: File): Observable<NexusDocument> { const data = new FormData(); data.append('file', file); return this.http.post<NexusDocument>(`${this.base}/documents`, data); }
  renameDocument(id: string, title: string): Observable<NexusDocument> { return this.http.patch<NexusDocument>(`${this.base}/documents/${id}/rename`, { title }); }
  deleteDocument(id: string): Observable<void> { return this.http.delete<void>(`${this.base}/documents/${id}`); }
  documentContent(id: string, download = false): Observable<Blob> { return this.http.get(`${this.base}/documents/${id}/content${download ? '?download=true' : ''}`, { responseType: 'blob' }); }
  documentVersions(id: string): Observable<DocumentVersion[]> { return this.http.get<DocumentVersion[]>(`${this.base}/documents/${id}/versions`); }
  uploadDocumentVersion(id: string, file: File): Observable<NexusDocument> { const data = new FormData(); data.append('file', file); return this.http.post<NexusDocument>(`${this.base}/documents/${id}/versions`, data); }
  updateDocumentPermissions(id: string, accessLevel: string, allowedRoles: string[]): Observable<NexusDocument> { return this.http.patch<NexusDocument>(`${this.base}/documents/${id}/permissions`, { accessLevel, allowedRoles }); }
  summarizeDocument(id: string): Observable<{ summary: string; mode: string; model: string | null }> { return this.http.post<{ summary: string; mode: string; model: string | null }>(`${this.base}/documents/${id}/summary`, {}); }
  updateProfile(displayName: string): Observable<{ token: string; user: SessionUser }> { return this.http.patch<{ token: string; user: SessionUser }>(`${this.base}/auth/me`, { displayName }); }

  // compare & extraction
  compare(leftId: string, rightId: string): Observable<CompareResult> { return this.http.post<CompareResult>(`${this.base}/compare`, { leftId, rightId }); }
  compareSummary(leftId: string, rightId: string): Observable<CompareResult> { return this.http.post<CompareResult>(`${this.base}/compare/summary`, { leftId, rightId }); }
  extractions(): Observable<ExtractionRecord[]> { return this.http.get<ExtractionRecord[]>(`${this.base}/extraction`); }
  runExtraction(documentId: string): Observable<ExtractionRecord> { return this.http.post<ExtractionRecord>(`${this.base}/extraction/run`, { documentId }); }
  saveExtraction(id: string, fields: ExtractedField[], status: string): Observable<ExtractionRecord> { return this.http.put<ExtractionRecord>(`${this.base}/extraction/${id}`, { fields, status }); }

  // workflows & approvals
  workflows(): Observable<Workflow[]> { return this.http.get<Workflow[]>(`${this.base}/workflows`); }
  createWorkflow(payload: Partial<Workflow>): Observable<Workflow> { return this.http.post<Workflow>(`${this.base}/workflows`, payload); }
  updateWorkflow(id: string, payload: Partial<Workflow>): Observable<Workflow> { return this.http.patch<Workflow>(`${this.base}/workflows/${id}`, payload); }
  deleteWorkflow(id: string): Observable<void> { return this.http.delete<void>(`${this.base}/workflows/${id}`); }
  runWorkflow(id: string, documentId: string): Observable<WorkflowRun> { return this.http.post<WorkflowRun>(`${this.base}/workflows/${id}/run`, { documentId }); }
  workflowRuns(): Observable<WorkflowRun[]> { return this.http.get<WorkflowRun[]>(`${this.base}/workflows/runs`); }
  approvals(): Observable<Approval[]> { return this.http.get<Approval[]>(`${this.base}/approvals`); }
  decideApproval(id: string, decision: 'Approved' | 'Rejected', comment = ''): Observable<Approval> { return this.http.post<Approval>(`${this.base}/approvals/${id}/decision`, { decision, comment }); }

  // agents
  agents(): Observable<Agent[]> { return this.http.get<Agent[]>(`${this.base}/agents`); }
  createAgent(a: Partial<Agent>): Observable<Agent> { return this.http.post<Agent>(`${this.base}/agents`, a); }
  updateAgent(id: string, a: Partial<Agent>): Observable<Agent> { return this.http.patch<Agent>(`${this.base}/agents/${id}`, a); }
  deleteAgent(id: string): Observable<void> { return this.http.delete<void>(`${this.base}/agents/${id}`); }
  runAgent(id: string, documentId: string, query: string): Observable<AgentRun> { return this.http.post<AgentRun>(`${this.base}/agents/${id}/run`, { documentId, query }); }
  agentRuns(): Observable<AgentRun[]> { return this.http.get<AgentRun[]>(`${this.base}/agents/runs`); }

  // integrations & MCP
  integrations(): Observable<IntegrationsOverview> { return this.http.get<IntegrationsOverview>(`${this.base}/integrations`); }
  connectSlack(webhookUrl: string): Observable<{ status: string }> { return this.http.post<{ status: string }>(`${this.base}/integrations/slack`, { webhookUrl }); }
  disconnectSlack(): Observable<{ status: string }> { return this.http.delete<{ status: string }>(`${this.base}/integrations/slack`); }
  invokeTool(tool: string, args: Record<string, string>): Observable<unknown> { return this.http.post<unknown>(`${this.base}/mcp/tools/${tool}`, args); }

  // workspace & administration
  members(): Observable<Member[]> { return this.http.get<Member[]>(`${this.base}/workspace/members`); }
  adminOverview(): Observable<AdminOverview> { return this.http.get<AdminOverview>(`${this.base}/admin/overview`); }
  inviteMember(name: string, email: string, role: string): Observable<{ user: Member; temporaryPassword: string }> { return this.http.post<{ user: Member; temporaryPassword: string }>(`${this.base}/admin/users`, { name, email, role }); }
  updateMember(id: string, patch: { role?: string; enabled?: boolean }): Observable<Member> { return this.http.patch<Member>(`${this.base}/admin/users/${id}`, patch); }
  audit(limit = 100): Observable<AuditRow[]> { return this.http.get<AuditRow[]>(`${this.base}/admin/audit`, { params: { limit } }); }
}
