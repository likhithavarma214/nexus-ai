import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Agent, AgentRun, ApiService, NexusDocument, ToolDef } from '../core/api.service';
import { errMsg, statusTone, timeAgo } from '../core/ui';

const TASKS: { id: Agent['task']; label: string; hint: string }[] = [
  { id: 'summarize', label: 'Summarize a document', hint: 'Key points, parties, dates, amounts' },
  { id: 'extract', label: 'Extract structured data', hint: 'Fields saved to Data Extraction for review' },
  { id: 'classify', label: 'Classify a document', hint: 'Invoice, contract, report, resume…' },
  { id: 'answer', label: 'Answer a question', hint: 'Searches across all documents you can access' }
];

@Component({
  selector: 'nexus-agents',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">AUTOMATION</div>
        <h1>AI Agents</h1>
        <p>Task-focused agents with their own instructions and approved tools. Every run is saved with its steps and result.</p>
      </div>
      <button class="btn primary" (click)="openEdit(null)">＋ New agent</button>
    </div>
    <p class="inline-error" *ngIf="error">{{error}}</p>

    <div class="agent-grid">
      <article class="panel agent-card" *ngFor="let a of agents" [class.off]="!a.enabled">
        <header>
          <span class="agent-icon">◇</span>
          <div><b>{{a.name}}</b><small>{{taskLabel(a.task)}}</small></div>
          <button class="switch" [class.on]="a.enabled" (click)="toggle(a)" role="switch" [attr.aria-checked]="a.enabled" [attr.aria-label]="(a.enabled?'Disable ':'Enable ')+a.name"><i></i></button>
        </header>
        <p>{{a.description || 'No description'}}</p>
        <div class="chips"><span class="chip" *ngFor="let t of a.tools">{{t}}</span><span class="chip none" *ngIf="!a.tools.length">no tools</span></div>
        <footer>
          <button class="btn primary compact" (click)="openRun(a)" [disabled]="!a.enabled">▶ Run</button>
          <button class="btn secondary compact" (click)="openEdit(a)">Edit</button>
          <button class="icon-button small" (click)="askDelete(a)" aria-label="Delete agent" title="Delete agent">🗑</button>
        </footer>
      </article>
      <div class="empty-block panel" *ngIf="loaded && !agents.length"><span class="empty-icon">◇</span><b>No agents yet</b><p>Create an agent to run summaries, extractions or document Q&amp;A on demand.</p></div>
    </div>

    <article class="panel run-detail" *ngIf="selectedRun as r">
      <div class="panel-heading">
        <div><h2>{{r.agentName}}</h2><p>{{r.input}} · {{r.triggeredBy}} · {{ago(r.startedAt)}}<span *ngIf="r.status!=='Running'"> · {{(r.durationMs/1000).toFixed(1)}}s</span></p></div>
        <span class="pill" [ngClass]="tone(r.status)"><span class="spin" *ngIf="r.status==='Running'"></span>{{r.status}}</span>
      </div>
      <ol class="steps"><li *ngFor="let s of r.steps" class="done"><b>✓</b><span>{{s}}</span></li><li class="running" *ngIf="r.status==='Running'"><b>…</b><span>Working. A local model can take up to a minute.</span></li></ol>
      <pre class="run-output" *ngIf="r.output">{{r.output}}</pre>
    </article>

    <article class="panel">
      <div class="panel-heading"><div><h2>Execution history</h2><p>Select a run to inspect its steps and result</p></div><button class="text-action" (click)="loadRuns()">↻ Refresh</button></div>
      <div class="empty-block" *ngIf="loaded && !runs.length"><b>No runs yet</b><p>Run an agent to see its history here.</p></div>
      <button class="history-row" *ngFor="let r of runs" (click)="selectedRun=r" [class.active]="selectedRun?.id===r.id">
        <span class="pill" [ngClass]="tone(r.status)">{{r.status}}</span>
        <span class="hr-main"><b>{{r.agentName}}</b><small>{{r.input}}</small></span>
        <span class="hr-time">{{ago(r.startedAt)}}</span>
      </button>
    </article>
  </section>

  <div class="modal-backdrop" *ngIf="modal==='edit'" (click)="onBackdrop($event)">
    <div class="modal wide" role="dialog" aria-modal="true" aria-labelledby="agentTitle">
      <div class="modal-head"><div><small>AGENT</small><h2 id="agentTitle">{{editing?'Edit agent':'New agent'}}</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <label for="agName">Name</label>
      <input id="agName" class="control full" [(ngModel)]="form.name" maxlength="80" placeholder="e.g. Contract risk reviewer">
      <label for="agDesc">Description</label>
      <input id="agDesc" class="control full" [(ngModel)]="form.description" maxlength="300" placeholder="What does this agent do?">
      <label for="agTask">Task</label>
      <select id="agTask" class="control full" [(ngModel)]="form.task"><option *ngFor="let t of tasks" [value]="t.id">{{t.label}}: {{t.hint}}</option></select>
      <label for="agIns">Instructions <span class="muted-copy">(used by summarize and answer tasks)</span></label>
      <textarea id="agIns" class="control full" rows="3" [(ngModel)]="form.instructions" maxlength="1500" placeholder="e.g. Always list payment terms and renewal dates first."></textarea>
      <label>Approved tools</label>
      <div class="tool-checks"><label class="check" *ngFor="let t of toolDefs"><input type="checkbox" [checked]="form.tools.includes(t.name)" (change)="toggleTool(t.name)"> {{t.name}}</label></div>
      <p class="inline-error" *ngIf="formError">{{formError}}</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn primary" (click)="save()" [disabled]="saving">{{saving?'Saving…':'Save agent'}}</button></div>
    </div>
  </div>

  <div class="modal-backdrop" *ngIf="modal==='run'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-head"><div><small>RUN AGENT</small><h2>{{target?.name}}</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <ng-container *ngIf="target?.task==='answer'; else docPick">
        <label for="runQ">Question</label>
        <textarea id="runQ" class="control full" rows="3" [(ngModel)]="runQuery" maxlength="500" placeholder="e.g. What are the payment terms?"></textarea>
      </ng-container>
      <ng-template #docPick>
        <label for="runDoc">Document</label>
        <select id="runDoc" class="control full" [(ngModel)]="runDocId"><option value="">Select a document…</option><option *ngFor="let d of docs" [value]="d.id">{{d.title}}</option></select>
      </ng-template>
      <p class="inline-error" *ngIf="formError">{{formError}}</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn primary" (click)="run()" [disabled]="saving">{{saving?'Starting…':'Start run'}}</button></div>
    </div>
  </div>

  <div class="modal-backdrop" *ngIf="modal==='delete'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-head"><div><small>PERMANENT ACTION</small><h2>Delete agent?</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <p class="dialog-copy"><b>{{target?.name}}</b> will be removed. Run history is kept.</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn danger-button" (click)="remove()" [disabled]="saving">Delete agent</button></div>
    </div>
  </div>`
})
export class AgentsComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);

  agents: Agent[] = [];
  runs: AgentRun[] = [];
  docs: NexusDocument[] = [];
  toolDefs: ToolDef[] = [];
  tasks = TASKS;
  loaded = false;
  error = '';
  formError = '';
  saving = false;
  modal: '' | 'edit' | 'run' | 'delete' = '';
  editing: Agent | null = null;
  target: Agent | null = null;
  selectedRun: AgentRun | null = null;
  runDocId = '';
  runQuery = '';
  form = { name: '', description: '', task: 'summarize' as Agent['task'], instructions: '', tools: [] as string[] };
  private timer?: ReturnType<typeof setInterval>;

  ago = timeAgo;
  tone = statusTone;

  ngOnInit(): void {
    this.api.agents().subscribe({
      next: a => { this.agents = a; this.loaded = true; const doc = this.route.snapshot.queryParamMap.get('doc'); if (doc) { this.runDocId = doc; } },
      error: e => { this.loaded = true; this.error = errMsg(e, 'Could not load agents.'); }
    });
    this.api.documents().subscribe(d => (this.docs = d));
    this.api.integrations().subscribe({ next: i => (this.toolDefs = i.mcp.tools) });
    this.loadRuns();
    this.timer = setInterval(() => { if (this.runs.some(r => r.status === 'Running')) this.loadRuns(); }, 2000);
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  loadRuns(): void {
    this.api.agentRuns().subscribe(r => {
      this.runs = r;
      if (this.selectedRun) this.selectedRun = r.find(x => x.id === this.selectedRun?.id) || this.selectedRun;
    });
  }

  taskLabel(t: string): string { return TASKS.find(x => x.id === t)?.label || t; }

  onBackdrop(e: MouseEvent): void {
    if (e.target === e.currentTarget) this.modal = '';
  }

  openEdit(a: Agent | null): void {
    this.editing = a;
    this.formError = '';
    this.form = a
      ? { name: a.name, description: a.description, task: a.task, instructions: a.instructions, tools: [...a.tools] }
      : { name: '', description: '', task: 'summarize', instructions: '', tools: [] };
    this.modal = 'edit';
  }

  toggleTool(name: string): void {
    this.form.tools = this.form.tools.includes(name) ? this.form.tools.filter(t => t !== name) : [...this.form.tools, name];
  }

  save(): void {
    if (!this.form.name.trim()) { this.formError = 'Give the agent a name.'; return; }
    this.saving = true;
    const req = this.editing ? this.api.updateAgent(this.editing.id, this.form) : this.api.createAgent(this.form);
    req.subscribe({
      next: a => {
        this.agents = this.editing ? this.agents.map(x => (x.id === a.id ? a : x)) : [...this.agents, a];
        this.saving = false;
        this.modal = '';
      },
      error: e => { this.saving = false; this.formError = errMsg(e, 'Could not save the agent.'); }
    });
  }

  toggle(a: Agent): void {
    this.api.updateAgent(a.id, { name: a.name, enabled: !a.enabled }).subscribe({
      next: u => (a.enabled = u.enabled),
      error: e => (this.error = errMsg(e, 'Could not update the agent.'))
    });
  }

  openRun(a: Agent): void {
    this.target = a;
    this.formError = '';
    this.runQuery = '';
    this.modal = 'run';
  }

  run(): void {
    if (!this.target) return;
    this.saving = true;
    this.api.runAgent(this.target.id, this.runDocId, this.runQuery).subscribe({
      next: r => {
        this.saving = false;
        this.modal = '';
        this.runs = [r, ...this.runs];
        this.selectedRun = r;
      },
      error: e => { this.saving = false; this.formError = errMsg(e, 'Could not start the run.'); }
    });
  }

  askDelete(a: Agent): void {
    this.target = a;
    this.modal = 'delete';
  }

  remove(): void {
    if (!this.target) return;
    const id = this.target.id;
    this.saving = true;
    this.api.deleteAgent(id).subscribe({
      next: () => { this.agents = this.agents.filter(a => a.id !== id); this.saving = false; this.modal = ''; },
      error: e => { this.saving = false; this.modal = ''; this.error = errMsg(e, 'Could not delete the agent.'); }
    });
  }
}
