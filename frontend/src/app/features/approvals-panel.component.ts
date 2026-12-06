import { Component, EventEmitter, Input, OnDestroy, OnInit, Output, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Approval, ApiService } from '../core/api.service';
import { errMsg, statusTone, timeAgo } from '../core/ui';

/** Human-approval queue: used on the Overview (compact) and the Workflows page. */
@Component({
  selector: 'nexus-approvals',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="approval-queue">
      <div class="empty-block" *ngIf="!loading && !visible.length">
        <span class="empty-icon">✓</span>
        <b>Nothing waiting for review</b>
        <p>When a workflow needs a human decision, the request shows up here.</p>
      </div>
      <article class="approval-card" *ngFor="let a of visible" [class.decided]="a.status!=='Pending'">
        <header>
          <div><b>{{a.documentTitle}}</b><small>{{a.workflowName}} · requested by {{a.requestedBy || 'System'}} · {{ago(a.createdAt)}}</small></div>
          <span class="pill" [ngClass]="tone(a.status)">{{a.status}}</span>
        </header>
        <p class="approval-summary" *ngIf="a.summary">{{a.summary}}</p>
        <ng-container *ngIf="a.status==='Pending'">
          <input class="control full" [(ngModel)]="comments[a.id]" maxlength="300" placeholder="Optional comment for the audit trail">
          <div class="approval-actions">
            <button class="btn secondary" [disabled]="busy===a.id" (click)="decide(a,'Rejected')">Reject</button>
            <button class="btn primary" [disabled]="busy===a.id" (click)="decide(a,'Approved')">{{busy===a.id?'Saving…':'Approve'}}</button>
          </div>
        </ng-container>
        <small class="approval-decided" *ngIf="a.status!=='Pending'">{{a.status}} by {{a.decidedBy}} · {{ago(a.decidedAt)}}<span *ngIf="a.comment"> — “{{a.comment}}”</span></small>
      </article>
      <p class="inline-error" *ngIf="error">{{error}}</p>
    </div>`
})
export class ApprovalsPanelComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  /** Compact mode shows only pending requests. */
  @Input() compact = false;
  @Output() changed = new EventEmitter<void>();

  items: Approval[] = [];
  comments: Record<string, string> = {};
  loading = true;
  busy = '';
  error = '';
  private timer?: ReturnType<typeof setInterval>;

  ago = timeAgo;
  tone = statusTone;

  get visible(): Approval[] {
    return this.compact ? this.items.filter(a => a.status === 'Pending') : this.items;
  }

  ngOnInit(): void {
    this.load();
    this.timer = setInterval(() => this.load(), 8000); // new requests appear without a refresh
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  load(): void {
    this.api.approvals().subscribe({
      next: a => { this.items = a; this.loading = false; },
      error: e => { this.loading = false; this.error = errMsg(e, 'Could not load approvals.'); }
    });
  }

  decide(a: Approval, decision: 'Approved' | 'Rejected'): void {
    this.busy = a.id;
    this.error = '';
    this.api.decideApproval(a.id, decision, this.comments[a.id] || '').subscribe({
      next: updated => {
        this.items = this.items.map(x => x.id === updated.id ? updated : x);
        this.busy = '';
        this.changed.emit();
      },
      error: e => { this.busy = ''; this.error = errMsg(e, 'Decision could not be saved.'); this.load(); }
    });
  }
}
