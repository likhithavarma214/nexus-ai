import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService, NexusDocument, Workflow, WorkflowRun } from '../core/api.service';
import { ApprovalsPanelComponent } from './approvals-panel.component';
import { errMsg, statusTone, timeAgo } from '../core/ui';

@Component({
  selector: 'nexus-workflows',
  standalone: true,
  imports: [CommonModule, FormsModule, ApprovalsPanelComponent],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">AUTOMATION</div>
        <h1>Workflow Studio</h1>
        <p>Trigger → AI processing → condition → human approval → notification. Runs are saved step by step.</p>
      </div>
      <button class="btn primary" (click)="openCreate()">＋ Create workflow</button>
    </div>

    <div class="flow-strip" aria-hidden="true">
      <span>Trigger</span><i>→</i><span>AI processing</span><i>→</i><span>Condition</span><i>→</i><span>Human approval</span><i>→</i><span>Notification</span>
    </div>

    <p class="inline-error" *ngIf="error">{{error}}</p>

    <div class="wf-layout">
      <div class="stack">
        <article class="panel">
          <div class="panel-heading"><div><h2>Workflows</h2><p>Enabled “document uploaded” workflows run automatically on every new upload</p></div><span class="pill info">{{workflows.length}}</span></div>
          <div class="empty-block" *ngIf="loaded && !workflows.length"><span class="empty-icon">⌘</span><b>No workflows yet</b><p>Create one to automate extraction and approval for new documents.</p><button class="btn primary" (click)="openCreate()">＋ Create workflow</button></div>
          <div class="wf-row" *ngFor="let w of workflows">
            <span class="wf-icon">⌘</span>
            <div class="wf-info">
              <b>{{w.name}}</b>
              <small>{{w.trigger}} → {{w.action||'Extract data'}} → {{w.requireApproval===false?'auto-complete':'approval'}}</small>
              <small class="wf-meta">{{w.runCount||0}} run{{w.runCount===1?'':'s'}} · last {{w.lastRunAt ? ago(w.lastRunAt) : 'never'}}</small>
            </div>
            <span class="pill" [ngClass]="w.enabled?'ok':'muted'">{{w.enabled?'Active':'Paused'}}</span>
            <button class="btn secondary compact" (click)="openRun(w)" [disabled]="!docs.length">▶ Run</button>
            <button class="switch" [class.on]="w.enabled" (click)="toggle(w)" [attr.aria-label]="(w.enabled?'Pause ':'Enable ')+w.name" role="switch" [attr.aria-checked]="w.enabled"><i></i></button>
            <button class="icon-button small" (click)="askDelete(w)" aria-label="Delete workflow" title="Delete workflow">🗑</button>
          </div>
        </article>

        <article class="panel">
          <div class="panel-heading"><div><h2>Run history</h2><p>Latest executions with every step</p></div><button class="text-action" (click)="loadRuns()">↻ Refresh</button></div>
          <div class="empty-block" *ngIf="loaded && !runs.length"><b>No runs yet</b><p>Run a workflow on a document, or upload one to trigger it automatically.</p></div>
          <div class="run-card" *ngFor="let r of runs">
            <header>
              <div><b>{{r.workflowName}}</b><small>{{r.documentTitle}} · {{r.triggeredBy || 'System'}} · {{ago(r.startedAt)}}</small></div>
              <span class="pill" [ngClass]="tone(r.status)"><span class="spin" *ngIf="r.status==='Running'"></span>{{r.status}}</span>
            </header>
            <ol class="steps">
              <li *ngFor="let s of r.steps" [ngClass]="s.status"><b>{{s.name}}</b><span>{{s.detail}}</span></li>
              <li class="running" *ngIf="r.status==='Running'"><b>Working…</b><span>AI processing can take a few seconds on a local model</span></li>
            </ol>
          </div>
        </article>
      </div>

      <article class="panel">
        <div class="panel-heading"><div><h2>Approval queue</h2><p>Human review before actions complete</p></div></div>
        <nexus-approvals (changed)="loadRuns()" />
      </article>
    </div>
  </section>

  <div class="modal-backdrop" *ngIf="modal==='create'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="wfCreateTitle">
      <div class="modal-head"><div><small>WORKFLOW BUILDER</small><h2 id="wfCreateTitle">Create workflow</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <label for="wfName">Name</label>
      <input id="wfName" class="control full" [(ngModel)]="form.name" maxlength="120" placeholder="e.g. Invoice intake review">
      <label for="wfTrigger">Trigger</label>
      <select id="wfTrigger" class="control full" [(ngModel)]="form.trigger">
        <option>Document uploaded</option>
        <option>Manual run</option>
      </select>
      <label for="wfAction">AI processing step</label>
      <select id="wfAction" class="control full" [(ngModel)]="form.action">
        <option>Extract data</option><option>Summarize</option><option>Classify</option>
      </select>
      <label class="check"><input type="checkbox" [(ngModel)]="form.requireApproval"> Require human approval before completing</label>
      <p class="inline-error" *ngIf="formError">{{formError}}</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn primary" (click)="create()" [disabled]="saving">{{saving?'Creating…':'Create workflow'}}</button></div>
    </div>
  </div>

  <div class="modal-backdrop" *ngIf="modal==='run'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-head"><div><small>RUN WORKFLOW</small><h2>{{target?.name}}</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <label for="wfDoc">Document</label>
      <select id="wfDoc" class="control full" [(ngModel)]="runDocId"><option value="">Select a document…</option><option *ngFor="let d of docs" [value]="d.id">{{d.title}}</option></select>
      <p class="inline-error" *ngIf="formError">{{formError}}</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn primary" (click)="run()" [disabled]="!runDocId || saving">{{saving?'Starting…':'Start run'}}</button></div>
    </div>
  </div>

  <div class="modal-backdrop" *ngIf="modal==='delete'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-head"><div><small>PERMANENT ACTION</small><h2>Delete workflow?</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <p class="dialog-copy"><b>{{target?.name}}</b> will stop running. Past run history is kept.</p>
      <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn danger-button" (click)="remove()" [disabled]="saving">Delete workflow</button></div>
    </div>
  </div>`
})
export class WorkflowsComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);

  workflows: Workflow[] = [];
  runs: WorkflowRun[] = [];
  docs: NexusDocument[] = [];
  loaded = false;
  error = '';
  formError = '';
  saving = false;
  modal: '' | 'create' | 'run' | 'delete' = '';
  target: Workflow | null = null;
  runDocId = '';
  form = { name: '', trigger: 'Document uploaded', action: 'Extract data', requireApproval: true };
  private timer?: ReturnType<typeof setInterval>;

  ago = timeAgo;
  tone = statusTone;

  ngOnInit(): void {
    this.load();
    this.api.documents().subscribe(d => (this.docs = d));
    // keep running workflows live without a manual refresh
    this.timer = setInterval(() => { if (this.runs.some(r => r.status === 'Running')) this.loadRuns(); }, 2500);
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  load(): void {
    this.api.workflows().subscribe({
      next: w => { this.workflows = w; this.loaded = true; },
      error: e => { this.loaded = true; this.error = errMsg(e, 'Could not load workflows.'); }
    });
    this.loadRuns();
  }

  loadRuns(): void {
    this.api.workflowRuns().subscribe(r => (this.runs = r));
  }

  onBackdrop(e: MouseEvent): void {
    if (e.target === e.currentTarget) this.modal = '';
  }

  openCreate(): void {
    this.form = { name: '', trigger: 'Document uploaded', action: 'Extract data', requireApproval: true };
    this.formError = '';
    this.modal = 'create';
  }

  create(): void {
    if (!this.form.name.trim()) { this.formError = 'Give the workflow a name.'; return; }
    this.saving = true;
    this.api.createWorkflow({ name: this.form.name.trim(), trigger: this.form.trigger, action: this.form.action, requireApproval: this.form.requireApproval, enabled: true }).subscribe({
      next: w => { this.workflows = [w, ...this.workflows]; this.saving = false; this.modal = ''; },
      error: e => { this.saving = false; this.formError = errMsg(e, 'Could not create the workflow.'); }
    });
  }

  toggle(w: Workflow): void {
    this.api.updateWorkflow(w.id, { enabled: !w.enabled }).subscribe({
      next: u => (w.enabled = u.enabled),
      error: e => (this.error = errMsg(e, 'Could not update the workflow.'))
    });
  }

  openRun(w: Workflow): void {
    this.target = w;
    this.runDocId = '';
    this.formError = '';
    this.modal = 'run';
  }

  run(): void {
    if (!this.target) return;
    this.saving = true;
    this.api.runWorkflow(this.target.id, this.runDocId).subscribe({
      next: r => {
        this.saving = false;
        this.modal = '';
        this.runs = [r, ...this.runs];
        this.api.workflows().subscribe(w => (this.workflows = w));
      },
      error: e => { this.saving = false; this.formError = errMsg(e, 'Could not start the run.'); }
    });
  }

  askDelete(w: Workflow): void {
    this.target = w;
    this.modal = 'delete';
  }

  remove(): void {
    if (!this.target) return;
    const id = this.target.id;
    this.saving = true;
    this.api.deleteWorkflow(id).subscribe({
      next: () => { this.workflows = this.workflows.filter(w => w.id !== id); this.saving = false; this.modal = ''; },
      error: e => { this.saving = false; this.modal = ''; this.error = errMsg(e, 'Could not delete the workflow.'); }
    });
  }
}
