import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService, IntegrationsOverview, NexusDocument, ToolDef } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { errMsg, statusTone } from '../core/ui';
import { API_ORIGIN } from '../core/env';

@Component({
  selector: 'nexus-integrations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">CONNECTIONS</div>
        <h1>Integrations &amp; MCP</h1>
        <p>Connect Nexus to the tools your team uses, and expose approved document tools to AI clients over the Model Context Protocol.</p>
      </div>
      <button class="btn secondary" (click)="load()">↻ Refresh status</button>
    </div>
    <p class="inline-error" *ngIf="error">{{error}}</p>

    <article class="panel ai-status" *ngIf="data as d">
      <div class="ai-status-main">
        <span class="status-dot" [ngClass]="d.ai.reachable ? 'ok' : 'bad'"></span>
        <div><b>AI model provider</b><small>{{d.ai.model}} · {{d.ai.provider}}</small></div>
      </div>
      <span class="pill" [ngClass]="d.ai.reachable ? 'ok' : 'bad'">{{d.ai.reachable ? 'Reachable' : (d.ai.configured ? 'Not reachable' : 'Not configured')}}</span>
      <p class="muted-copy" *ngIf="!d.ai.reachable">The assistant falls back to showing matching passages until the model is reachable. Start Ollama or set AI_BASE_URL / AI_API_KEY / AI_MODEL on the backend.</p>
    </article>

    <h2 class="section-title">Connectors</h2>
    <div class="connector-grid">
      <article class="panel connector" *ngFor="let c of data?.connectors">
        <header>
          <span class="conn-logo">{{c.name.slice(0,2)}}</span>
          <div><b>{{c.name}}</b><small>{{c.detail || c.status}}</small></div>
          <span class="pill" [ngClass]="tone(c.status)">{{c.status}}</span>
        </header>
        <p>{{c.description}}</p>
        <ng-container *ngIf="c.id==='slack'">
          <ng-container *ngIf="c.status!=='Connected'; else slackOn">
            <input class="control full" [(ngModel)]="webhook" placeholder="https://hooks.slack.com/services/…" [disabled]="!isAdmin" aria-label="Slack webhook URL" autocomplete="off">
            <button class="btn primary full" (click)="connectSlack()" [disabled]="!isAdmin || busy || webhook.length<20">{{busy?'Sending test message…':'Connect and send test message'}}</button>
            <small class="muted-copy" *ngIf="!isAdmin">Only workspace administrators can connect integrations.</small>
          </ng-container>
          <ng-template #slackOn><button class="btn secondary full" (click)="disconnectSlack()" [disabled]="!isAdmin || busy">Disconnect</button></ng-template>
        </ng-container>
        <div class="setup-note" *ngIf="!c.configurable">Not connected. This connector needs OAuth credentials from your {{c.name}} admin before it can be enabled, so it is intentionally shown as unavailable.</div>
      </article>
    </div>

    <h2 class="section-title">MCP server</h2>
    <article class="panel mcp-panel" *ngIf="data as d">
      <div class="mcp-endpoint">
        <div><small>ENDPOINT</small><code>POST {{apiOrigin}}{{d.mcp.endpoint}}</code></div>
        <div><small>PROTOCOL</small><code>{{d.mcp.protocol}}</code></div>
        <div><small>AUTH</small><code>Authorization: Bearer &lt;your session token&gt;</code></div>
      </div>
      <p class="muted-copy">Methods: <code>initialize</code>, <code>tools/list</code>, <code>tools/call</code>. Every call runs with the signed-in user’s permissions, so tools only see documents that user may read.</p>

      <div class="mcp-layout">
        <div class="tool-list">
          <button class="tool-row" *ngFor="let t of d.mcp.tools" [class.active]="tool?.name===t.name" (click)="pick(t)">
            <b>{{t.name}}</b><small>{{t.description}}</small>
          </button>
        </div>
        <div class="tool-try" *ngIf="tool as t; else pickTool">
          <h3>{{t.name}}</h3>
          <p class="muted-copy">{{t.description}}</p>
          <ng-container *ngFor="let key of argKeys(t)">
            <label [for]="'arg-'+key">{{key}} <span class="muted-copy">{{t.inputSchema.properties[key].description}}</span></label>
            <select *ngIf="isDocArg(key); else textArg" class="control full" [id]="'arg-'+key" [(ngModel)]="args[key]"><option value="">Select a document…</option><option *ngFor="let doc of docs" [value]="doc.id">{{doc.title}}</option></select>
            <ng-template #textArg><input class="control full" [id]="'arg-'+key" [(ngModel)]="args[key]" autocomplete="off"></ng-template>
          </ng-container>
          <button class="btn primary" (click)="invoke(t)" [disabled]="invoking">{{invoking?'Running…':'▶ Call tool'}}</button>
          <p class="inline-error" *ngIf="toolError">{{toolError}}</p>
          <pre class="run-output" *ngIf="toolOutput">{{toolOutput}}</pre>
        </div>
        <ng-template #pickTool><div class="empty-block"><span class="empty-icon">⌁</span><b>Choose a tool</b><p>Pick a tool on the left to try it against your own documents.</p></div></ng-template>
      </div>
    </article>
  </section>`
})
export class IntegrationsComponent implements OnInit {
  apiOrigin = API_ORIGIN || location.origin;
  private api = inject(ApiService);
  private auth = inject(AuthService);

  data: IntegrationsOverview | null = null;
  docs: NexusDocument[] = [];
  error = '';
  webhook = '';
  busy = false;
  tool: ToolDef | null = null;
  args: Record<string, string> = {};
  invoking = false;
  toolError = '';
  toolOutput = '';
  tone = statusTone;

  get isAdmin(): boolean { return /administrator/i.test(this.auth.user?.role || ''); }

  ngOnInit(): void {
    this.load();
    this.api.documents().subscribe(d => (this.docs = d));
  }

  load(): void {
    this.api.integrations().subscribe({
      next: d => { this.data = d; this.error = ''; },
      error: e => (this.error = errMsg(e, 'Could not load integrations.'))
    });
  }

  connectSlack(): void {
    this.busy = true;
    this.error = '';
    this.api.connectSlack(this.webhook.trim()).subscribe({
      next: () => { this.busy = false; this.webhook = ''; this.load(); },
      error: e => { this.busy = false; this.error = errMsg(e, 'Could not connect Slack.'); }
    });
  }

  disconnectSlack(): void {
    this.busy = true;
    this.api.disconnectSlack().subscribe({
      next: () => { this.busy = false; this.load(); },
      error: e => { this.busy = false; this.error = errMsg(e, 'Could not disconnect Slack.'); }
    });
  }

  pick(t: ToolDef): void {
    this.tool = t;
    this.args = {};
    this.toolOutput = '';
    this.toolError = '';
  }

  argKeys(t: ToolDef): string[] { return Object.keys(t.inputSchema.properties); }
  isDocArg(k: string): boolean { return /(documentId|leftId|rightId)$/.test(k); }

  invoke(t: ToolDef): void {
    this.invoking = true;
    this.toolError = '';
    this.toolOutput = '';
    this.api.invokeTool(t.name, this.args).subscribe({
      next: out => { this.invoking = false; this.toolOutput = JSON.stringify(out, null, 2); },
      error: e => { this.invoking = false; this.toolError = errMsg(e, 'Tool call failed.'); }
    });
  }
}
