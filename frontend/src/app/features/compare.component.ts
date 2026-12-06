import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ApiService, CompareResult, DiffChange, NexusDocument } from '../core/api.service';
import { errMsg } from '../core/ui';

@Component({
  selector: 'nexus-compare',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">DOCUMENT INTELLIGENCE</div>
        <h1>Document Compare</h1>
        <p>Find what changed between two documents or two versions of a contract: clauses, dates, amounts and terms.</p>
      </div>
    </div>

    <div class="panel compare-picker">
      <div class="picker-field">
        <label for="cmpLeft">Original document</label>
        <select id="cmpLeft" class="control full" [(ngModel)]="leftId" (ngModelChange)="result=null">
          <option value="">Select a document…</option>
          <option *ngFor="let d of docs" [value]="d.id">{{d.title}} · v{{d.versionNumber||1}}</option>
        </select>
      </div>
      <button class="btn secondary swap" (click)="swap()" [disabled]="!leftId && !rightId" aria-label="Swap documents" title="Swap documents">⇄</button>
      <div class="picker-field">
        <label for="cmpRight">Revised document</label>
        <select id="cmpRight" class="control full" [(ngModel)]="rightId" (ngModelChange)="result=null">
          <option value="">Select a document…</option>
          <option *ngFor="let d of docs" [value]="d.id">{{d.title}} · v{{d.versionNumber||1}}</option>
        </select>
      </div>
      <button class="btn primary compare-go" (click)="run()" [disabled]="busy || !leftId || !rightId || leftId===rightId">{{busy?'Comparing…':'Compare documents'}}</button>
    </div>
    <p class="inline-error" *ngIf="error">{{error}}</p>
    <p class="hint-line" *ngIf="docs.length<2 && loaded">You need at least two readable documents. Upload them in the Documents tab first.</p>

    <div class="empty-block big" *ngIf="!result && !busy && !error && docs.length>=2">
      <span class="empty-icon">⇄</span>
      <b>Pick two documents to compare</b>
      <p>Nexus aligns the documents clause by clause, highlights the exact words that changed, and lists changed dates, amounts and durations.</p>
    </div>

    <ng-container *ngIf="result as r">
      <div class="compare-stats">
        <article class="panel similarity-card">
          <div class="ring" [style.--pct]="r.similarity"><b>{{r.similarity}}<small>%</small></b></div>
          <div><b>Similarity</b><small>{{r.left.title}} ↔ {{r.right.title}}</small></div>
        </article>
        <article class="panel mini-stat changed"><strong>{{r.changed}}</strong><span>Changed</span></article>
        <article class="panel mini-stat added"><strong>{{r.added}}</strong><span>Added</span></article>
        <article class="panel mini-stat removed"><strong>{{r.removed}}</strong><span>Removed</span></article>
        <article class="panel mini-stat"><strong>{{r.unchanged}}</strong><span>Unchanged</span></article>
      </div>

      <article class="panel summary-card">
        <div class="panel-heading">
          <div><h2>Summary</h2><p>{{r.summaryMode==='ai' ? 'Written by the AI model from the detected differences' : 'Generated from the detected differences'}}</p></div>
          <button class="btn secondary" (click)="aiSummary()" [disabled]="aiBusy || r.summaryMode==='ai'">{{aiBusy?'Writing…':(r.summaryMode==='ai'?'✓ AI summary':'✧ Write AI summary')}}</button>
        </div>
        <p class="summary-text">{{r.summary}}</p>
        <small class="muted-copy">Comparison results support, not replace, human review for legal, financial or other high-impact decisions.</small>
      </article>

      <article class="panel" *ngIf="r.keyDifferences.length">
        <div class="panel-heading"><div><h2>Key differences</h2><p>Changed dates, amounts, durations and percentages per clause</p></div><span class="pill info">{{r.keyDifferences.length}}</span></div>
        <div class="table-wrap">
          <table class="kd-table">
            <thead><tr><th>CLAUSE</th><th>WHAT</th><th>BEFORE</th><th></th><th>AFTER</th></tr></thead>
            <tbody>
              <tr *ngFor="let k of r.keyDifferences">
                <td><b>{{k.clause}}</b></td>
                <td><span class="pill muted">{{k.category}}</span></td>
                <td><span class="before">{{k.left || '—'}}</span></td>
                <td class="arrow">→</td>
                <td><span class="after">{{k.right || '—'}}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </article>

      <article class="panel">
        <div class="panel-heading">
          <div><h2>Clause-by-clause</h2><p>{{shown.length}} of {{r.changes.length}} clauses shown</p></div>
          <div class="seg">
            <button [class.on]="!showAll" (click)="showAll=false">Differences</button>
            <button [class.on]="showAll" (click)="showAll=true">All</button>
          </div>
        </div>
        <div class="diff-head"><span>{{r.left.title}}</span><span>{{r.right.title}}</span></div>
        <div class="diff-row" *ngFor="let c of shown" [ngClass]="c.type">
          <div class="diff-cell left">
            <span class="diff-tag" *ngIf="c.type!=='same'">{{c.type==='added' ? '' : (c.type==='removed' ? 'Removed' : 'Before')}}</span>
            <p *ngIf="c.leftText!==null"><ng-container *ngFor="let p of c.leftParts"><mark *ngIf="p.changed; else plainL">{{p.text}}</mark><ng-template #plainL>{{p.text}}</ng-template></ng-container></p>
            <p class="none" *ngIf="c.leftText===null">— not present —</p>
          </div>
          <div class="diff-cell right">
            <span class="diff-tag" *ngIf="c.type!=='same'">{{c.type==='removed' ? '' : (c.type==='added' ? 'Added' : 'After')}}</span>
            <p *ngIf="c.rightText!==null"><ng-container *ngFor="let p of c.rightParts"><mark *ngIf="p.changed; else plainR">{{p.text}}</mark><ng-template #plainR>{{p.text}}</ng-template></ng-container></p>
            <p class="none" *ngIf="c.rightText===null">— not present —</p>
          </div>
        </div>
        <div class="empty-block" *ngIf="!shown.length"><b>No differences found</b><p>The two documents have identical clauses.</p></div>
      </article>
    </ng-container>
  </section>`
})
export class CompareComponent implements OnInit {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);

  docs: NexusDocument[] = [];
  loaded = false;
  leftId = '';
  rightId = '';
  result: CompareResult | null = null;
  busy = false;
  aiBusy = false;
  error = '';
  showAll = false;

  get shown(): DiffChange[] {
    return (this.result?.changes || []).filter(c => this.showAll || c.type !== 'same');
  }

  ngOnInit(): void {
    this.leftId = this.route.snapshot.queryParamMap.get('left') || '';
    this.api.documents().subscribe({
      next: d => {
        this.docs = d;
        this.loaded = true;
        // sensible default: two most recent documents sharing a name stem (e.g. contract_v1 / contract_v2)
        if (!this.leftId && d.length >= 2) {
          const pair = this.likelyPair(d);
          if (pair) { this.leftId = pair[0].id; this.rightId = pair[1].id; }
        }
      },
      error: e => { this.loaded = true; this.error = errMsg(e, 'Could not load documents.'); }
    });
  }

  private likelyPair(d: NexusDocument[]): [NexusDocument, NexusDocument] | null {
    const stem = (t: string) => t.toLowerCase().replace(/\.[a-z0-9]+$/, '').replace(/[\s_-]*(v|ver|version)?\s*\d+$/, '');
    for (const a of d) {
      const b = d.find(x => x.id !== a.id && stem(x.title) === stem(a.title));
      if (b) return a.createdAt <= b.createdAt ? [a, b] : [b, a];
    }
    return null;
  }

  swap(): void {
    [this.leftId, this.rightId] = [this.rightId, this.leftId];
    this.result = null;
  }

  run(): void {
    this.busy = true;
    this.error = '';
    this.result = null;
    this.api.compare(this.leftId, this.rightId).subscribe({
      next: r => { this.result = r; this.busy = false; },
      error: e => { this.busy = false; this.error = errMsg(e, 'Comparison failed.'); }
    });
  }

  aiSummary(): void {
    this.aiBusy = true;
    this.api.compareSummary(this.leftId, this.rightId).subscribe({
      next: r => { if (this.result) { this.result = { ...this.result, summary: r.summary, summaryMode: r.summaryMode }; } this.aiBusy = false; },
      error: e => { this.aiBusy = false; this.error = errMsg(e, 'Could not write the AI summary.'); }
    });
  }
}
