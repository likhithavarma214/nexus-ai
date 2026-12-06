import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminOverview, ApiService, AuditRow, Member } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { errMsg, initialsOf, timeAgo } from '../core/ui';

@Component({
  selector: 'nexus-admin',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">GOVERNANCE</div>
        <h1>Administration</h1>
        <p>Manage members and roles, check platform health and review the audit trail.</p>
      </div>
      <button class="btn primary" *ngIf="data" (click)="openInvite()">＋ Add member</button>
    </div>

    <div class="empty-block big panel" *ngIf="forbidden"><span class="empty-icon">⌑</span><b>Administrator access required</b><p>Ask a workspace administrator for access to this area.</p></div>
    <p class="inline-error" *ngIf="error">{{error}}</p>

    <ng-container *ngIf="data as d">
      <div class="stats-grid admin-stats">
        <article class="panel stat-card"><div class="stat-top"><span>Members</span></div><strong>{{d.members.length}}</strong><small>{{activeCount}} active</small></article>
        <article class="panel stat-card"><div class="stat-top"><span>Documents</span></div><strong>{{d.documents}}</strong><small>{{d.privateDocuments}} private · {{d.restrictedDocuments}} restricted</small></article>
        <article class="panel stat-card"><div class="stat-top"><span>Storage</span></div><strong>{{storage(d.storageBytes)}}</strong><small>of {{storage(d.storageQuotaBytes)}}</small></article>
        <article class="panel stat-card"><div class="stat-top"><span>AI model</span></div><strong class="model-name">{{d.aiModel}}</strong><small><span class="status-dot inline" [ngClass]="d.aiReachable?'ok':'bad'"></span>{{d.aiReachable ? 'Reachable' : (d.aiConfigured ? 'Not reachable' : 'Not configured')}}</small></article>
      </div>

      <article class="panel">
        <div class="panel-heading"><div><h2>Members &amp; roles</h2><p>Role changes apply at the member’s next sign-in</p></div></div>
        <div class="table-wrap">
          <table class="member-table">
            <thead><tr><th>MEMBER</th><th>ROLE</th><th>STATUS</th><th>JOINED</th></tr></thead>
            <tbody>
              <tr *ngFor="let m of d.members">
                <td><div class="table-doc"><span class="member-avatar">{{ini(m.name)}}</span><div class="who"><b>{{m.name}}<span class="you" *ngIf="isSelf(m)">You</span></b><small>{{m.email}}</small></div></div></td>
                <td><select class="control" [ngModel]="m.role" (ngModelChange)="setRole(m,$event)" [disabled]="isSelf(m)" [attr.aria-label]="'Role for '+m.name"><option *ngFor="let r of d.roles" [value]="r">{{r}}</option></select></td>
                <td><button class="switch" [class.on]="m.enabled" (click)="setEnabled(m)" [disabled]="isSelf(m)" role="switch" [attr.aria-checked]="m.enabled" [attr.aria-label]="(m.enabled?'Disable ':'Enable ')+m.name"><i></i></button> <span class="switch-label">{{m.enabled?'Active':'Disabled'}}</span></td>
                <td>{{ago(m.createdAt)}}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </article>

      <article class="panel">
        <div class="panel-heading">
          <div><h2>Audit log</h2><p>Who did what, most recent first</p></div>
          <div class="audit-tools">
            <select class="control" [(ngModel)]="auditType" aria-label="Filter by type"><option value="">All activity</option><option *ngFor="let t of auditTypes" [value]="t">{{t}}</option></select>
            <button class="btn secondary compact" (click)="loadAudit()">↻ Refresh</button>
          </div>
        </div>
        <div class="table-wrap">
          <table class="audit-table">
            <thead><tr><th>WHEN</th><th>ACTOR</th><th>ACTION</th><th>DETAIL</th><th>TYPE</th></tr></thead>
            <tbody>
              <tr *ngFor="let a of filteredAudit"><td class="nowrap">{{a.createdAt | date:'MMM d, h:mm a'}}</td><td>{{a.actor}}</td><td><b>{{a.title}}</b></td><td class="detail-cell">{{a.detail}}</td><td><span class="pill muted">{{a.type}}</span></td></tr>
              <tr *ngIf="!filteredAudit.length"><td colspan="5" class="empty-state">No audit entries match.</td></tr>
            </tbody>
          </table>
        </div>
      </article>

      <article class="panel">
        <div class="panel-heading"><div><h2>Security posture</h2><p>What the backend enforces today</p></div></div>
        <ul class="posture">
          <li class="ok">Passwords hashed with BCrypt; sessions are signed 12-hour bearer tokens</li>
          <li class="ok">Every API call is workspace-scoped; Private and Restricted documents are filtered in lists, search, AI retrieval, compare, extraction and MCP tools</li>
          <li class="ok">Only a document’s owner or an administrator can change its access or delete it</li>
          <li class="ok">AI provider keys stay on the backend; retrieved document text is treated as untrusted input</li>
          <li class="ok">Admin actions, document changes, AI queries, extractions and approvals are written to the audit log</li>
          <li class="warn">Not yet included: SSO/OIDC, password reset e-mail, refresh-token rotation and per-IP rate limiting</li>
        </ul>
      </article>
    </ng-container>
  </section>

  <div class="modal-backdrop" *ngIf="modal==='invite'" (click)="onBackdrop($event)">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="invTitle">
      <div class="modal-head"><div><small>MEMBERS</small><h2 id="invTitle">{{created ? 'Member added' : 'Add member'}}</h2></div><button class="icon-button" (click)="modal=''" aria-label="Close">×</button></div>
      <ng-container *ngIf="!created; else done">
        <label for="invName">Full name</label><input id="invName" class="control full" [(ngModel)]="form.name" maxlength="80" autocomplete="off">
        <label for="invEmail">Work email</label><input id="invEmail" type="email" class="control full" [(ngModel)]="form.email" autocomplete="off">
        <label for="invRole">Role</label><select id="invRole" class="control full" [(ngModel)]="form.role"><option *ngFor="let r of data?.roles" [value]="r">{{r}}</option></select>
        <p class="inline-error" *ngIf="formError">{{formError}}</p>
        <div class="modal-actions"><button class="btn secondary" (click)="modal=''">Cancel</button><button class="btn primary" (click)="invite()" [disabled]="saving">{{saving?'Adding…':'Add member'}}</button></div>
      </ng-container>
      <ng-template #done>
        <p class="dialog-copy"><b>{{created?.user?.name}}</b> can now sign in with the temporary password below. It is shown only once; no e-mail is sent from this build, so share it securely.</p>
        <div class="temp-pass"><code>{{created?.temporaryPassword}}</code><button class="btn secondary compact" (click)="copy()">{{copied?'Copied ✓':'Copy'}}</button></div>
        <div class="modal-actions"><button class="btn primary" (click)="modal=''">Done</button></div>
      </ng-template>
    </div>
  </div>`
})
export class AdminComponent implements OnInit {
  private api = inject(ApiService);
  private auth = inject(AuthService);

  data: AdminOverview | null = null;
  audit: AuditRow[] = [];
  auditType = '';
  forbidden = false;
  error = '';
  modal: '' | 'invite' = '';
  form = { name: '', email: '', role: 'Workspace member' };
  formError = '';
  saving = false;
  created: { user: Member; temporaryPassword: string } | null = null;
  copied = false;
  ago = timeAgo;
  ini = initialsOf;

  get activeCount(): number { return this.data?.members.filter(m => m.enabled).length || 0; }
  get auditTypes(): string[] { return [...new Set(this.audit.map(a => a.type))].sort(); }
  get filteredAudit(): AuditRow[] { return this.audit.filter(a => !this.auditType || a.type === this.auditType); }

  ngOnInit(): void {
    this.api.adminOverview().subscribe({
      next: d => { this.data = d; this.loadAudit(); },
      error: e => {
        if (e?.status === 403) this.forbidden = true;
        else this.error = errMsg(e, 'Could not load administration data.');
      }
    });
  }

  loadAudit(): void {
    this.api.audit(150).subscribe({ next: a => (this.audit = a), error: e => (this.error = errMsg(e, 'Could not load the audit log.')) });
  }

  storage(b: number): string {
    return b >= 1073741824 ? (b / 1073741824).toFixed(1) + ' GB' : b >= 1048576 ? (b / 1048576).toFixed(1) + ' MB' : Math.max(0, Math.round(b / 1024)) + ' KB';
  }

  isSelf(m: Member): boolean { return (m.email || '').toLowerCase() === (this.auth.user?.email || '').toLowerCase(); }

  setRole(m: Member, role: string): void {
    this.api.updateMember(m.id, { role }).subscribe({
      next: u => { m.role = u.role; this.loadAudit(); },
      error: e => { this.error = errMsg(e, 'Could not change the role.'); this.reload(); }
    });
  }

  setEnabled(m: Member): void {
    this.api.updateMember(m.id, { enabled: !m.enabled }).subscribe({
      next: u => { m.enabled = u.enabled; this.loadAudit(); },
      error: e => (this.error = errMsg(e, 'Could not update the member.'))
    });
  }

  private reload(): void {
    this.api.adminOverview().subscribe(d => (this.data = d));
  }

  onBackdrop(e: MouseEvent): void {
    if (e.target === e.currentTarget) this.modal = '';
  }

  openInvite(): void {
    this.form = { name: '', email: '', role: 'Workspace member' };
    this.formError = '';
    this.created = null;
    this.copied = false;
    this.modal = 'invite';
  }

  invite(): void {
    this.saving = true;
    this.formError = '';
    this.api.inviteMember(this.form.name, this.form.email, this.form.role).subscribe({
      next: r => { this.saving = false; this.created = r; this.reload(); this.loadAudit(); },
      error: e => { this.saving = false; this.formError = errMsg(e, 'Could not add the member.'); }
    });
  }

  copy(): void {
    navigator.clipboard?.writeText(this.created?.temporaryPassword || '').then(() => (this.copied = true));
  }
}
