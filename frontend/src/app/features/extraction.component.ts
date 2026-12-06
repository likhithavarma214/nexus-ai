import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ApiService, ExtractedField, ExtractionRecord, NexusDocument } from '../core/api.service';
import { downloadText, errMsg, statusTone, timeAgo } from '../core/ui';

@Component({
  selector: 'nexus-extraction',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  <section class="page fade-in">
    <div class="page-heading">
      <div>
        <div class="eyebrow">STRUCTURED DATA</div>
        <h1>Data Extraction</h1>
        <p>Pull dates, amounts, parties and labelled values out of documents, then review and correct them before they feed a workflow.</p>
      </div>
    </div>

    <div class="extract-layout">
      <aside class="panel extract-side">
        <div class="panel-heading"><div><h2>Run extraction</h2><p>Choose a document</p></div></div>
        <select class="control full" [(ngModel)]="docId" aria-label="Document to extract">
          <option value="">Select a document…</option>
          <option *ngFor="let d of docs" [value]="d.id">{{d.title}}</option>
        </select>
        <button class="btn primary full" (click)="run()" [disabled]="!docId || busy">{{busy?'Extracting…':'Extract fields'}}</button>
        <p class="inline-error" *ngIf="error">{{error}}</p>

        <h3 class="side-title">Recent extractions</h3>
        <div class="empty-mini" *ngIf="!records.length">Nothing extracted yet.</div>
        <button class="record-row" *ngFor="let r of records" [class.active]="current?.id===r.id" (click)="open(r)">
          <span class="file-badge">{{r.docType.slice(0,3).toUpperCase()}}</span>
          <span class="rr-text"><b>{{r.documentTitle}}</b><small>{{r.fields.length}} fields · {{ago(r.updatedAt)}}</small></span>
          <span class="pill" [ngClass]="tone(r.status)">{{r.status==='Verified'?'✓':'•'}}</span>
        </button>
      </aside>

      <div class="extract-main">
        <div class="empty-block big panel" *ngIf="!current">
          <span class="empty-icon">▦</span>
          <b>No extraction selected</b>
          <p>Run an extraction on a document, or open a recent one. Every value can be edited, and confidence scores show which values to double-check.</p>
        </div>

        <article class="panel" *ngIf="current as rec">
          <div class="panel-heading">
            <div>
              <h2>{{rec.documentTitle}}</h2>
              <p>Detected as <b>{{rec.docType}}</b> · type confidence {{pct(rec.typeConfidence)}}% · version {{rec.documentVersion}}</p>
            </div>
            <span class="pill" [ngClass]="tone(rec.status)">{{rec.status}}</span>
          </div>

          <div class="review-note" *ngIf="lowCount">⚠ {{lowCount}} value{{lowCount>1?'s':''}} with low confidence. Check them against the source before verifying.</div>

          <div class="field-table" *ngIf="draft.length; else noFields">
            <div class="ft-head"><span>FIELD</span><span>VALUE</span><span>CONFIDENCE</span><span></span></div>
            <div class="ft-row" *ngFor="let f of draft; let i=index" [class.low]="f.confidence<0.75">
              <input class="control" [(ngModel)]="f.label" (ngModelChange)="dirty=true" maxlength="60" [attr.aria-label]="'Field name '+(i+1)">
              <input class="control" [(ngModel)]="f.value" (ngModelChange)="dirty=true" maxlength="400" [attr.aria-label]="'Value of '+f.label" [title]="f.source ? 'Source: '+f.source : ''">
              <div class="conf" [title]="f.source ? 'Source: '+f.source : ''"><i [style.width.%]="pct(f.confidence)" [ngClass]="f.confidence>=0.9?'hi':f.confidence>=0.75?'mid':'lo'"></i><span>{{pct(f.confidence)}}%</span></div>
              <button class="icon-button small" (click)="remove(i)" aria-label="Remove field" title="Remove field">×</button>
            </div>
          </div>
          <ng-template #noFields><div class="empty-block"><b>No fields detected</b><p>This document has no labelled values or recognisable dates and amounts. Add fields manually if needed.</p></div></ng-template>

          <div class="extract-actions">
            <button class="btn secondary" (click)="addField()">＋ Add field</button>
            <span class="spacer"></span>
            <button class="btn secondary" (click)="exportJson(rec)" [disabled]="!draft.length">Export JSON</button>
            <button class="btn secondary" (click)="exportCsv(rec)" [disabled]="!draft.length">Export CSV</button>
            <button class="btn secondary" (click)="save('Needs review')" [disabled]="saving || !dirty">Save draft</button>
            <button class="btn primary" (click)="save('Verified')" [disabled]="saving">{{saving?'Saving…':'✓ Verify & save'}}</button>
          </div>
          <small class="muted-copy" *ngIf="rec.reviewedBy">Verified by {{rec.reviewedBy}} · {{ago(rec.updatedAt)}}</small>
        </article>
      </div>
    </div>
  </section>`
})
export class ExtractionComponent implements OnInit {
  private api = inject(ApiService);
  private route = inject(ActivatedRoute);

  docs: NexusDocument[] = [];
  records: ExtractionRecord[] = [];
  current: ExtractionRecord | null = null;
  draft: ExtractedField[] = [];
  docId = '';
  busy = false;
  saving = false;
  dirty = false;
  error = '';

  ago = timeAgo;
  tone = statusTone;

  get lowCount(): number { return this.draft.filter(f => f.confidence < 0.75).length; }
  pct(v: number): number { return Math.round(v * 100); }

  ngOnInit(): void {
    this.docId = this.route.snapshot.queryParamMap.get('doc') || '';
    this.api.documents().subscribe(d => (this.docs = d));
    this.api.extractions().subscribe(r => {
      this.records = r;
      const existing = r.find(x => x.documentId === this.docId);
      if (existing) this.open(existing);
      else if (this.docId) this.run();
    });
  }

  open(r: ExtractionRecord): void {
    this.current = r;
    this.docId = r.documentId;
    this.draft = r.fields.map(f => ({ ...f }));
    this.dirty = false;
    this.error = '';
  }

  run(): void {
    this.busy = true;
    this.error = '';
    this.api.runExtraction(this.docId).subscribe({
      next: r => { this.busy = false; this.upsert(r); this.open(r); },
      error: e => { this.busy = false; this.error = errMsg(e, 'Extraction failed.'); }
    });
  }

  addField(): void {
    this.draft = [...this.draft, { key: '', label: 'New field', value: '', confidence: 1, source: '' }];
    this.dirty = true;
  }

  remove(i: number): void {
    this.draft = this.draft.filter((_, idx) => idx !== i);
    this.dirty = true;
  }

  save(status: 'Needs review' | 'Verified'): void {
    if (!this.current) return;
    this.saving = true;
    const fields = this.draft.filter(f => f.label.trim() && f.value.trim()).map(f => ({ ...f, confidence: this.dirty && status === 'Verified' ? Math.max(f.confidence, 0.95) : f.confidence }));
    this.api.saveExtraction(this.current.id, fields, status).subscribe({
      next: r => { this.saving = false; this.upsert(r); this.open(r); },
      error: e => { this.saving = false; this.error = errMsg(e, 'Could not save.'); }
    });
  }

  private upsert(r: ExtractionRecord): void {
    this.records = [r, ...this.records.filter(x => x.id !== r.id)];
  }

  exportJson(rec: ExtractionRecord): void {
    const obj: Record<string, string> = {};
    this.draft.forEach(f => (obj[f.label] = f.value));
    downloadText(this.base(rec) + '.json', JSON.stringify({ document: rec.documentTitle, type: rec.docType, status: rec.status, fields: obj }, null, 2), 'application/json');
  }

  exportCsv(rec: ExtractionRecord): void {
    const q = (s: string) => '"' + s.replace(/"/g, '""') + '"';
    const rows = ['Field,Value,Confidence', ...this.draft.map(f => [q(f.label), q(f.value), this.pct(f.confidence) + '%'].join(','))];
    downloadText(this.base(rec) + '.csv', rows.join('\r\n'), 'text/csv');
  }

  private base(rec: ExtractionRecord): string {
    return rec.documentTitle.replace(/\.[^.]+$/, '').replace(/[^a-z0-9_-]+/gi, '_') + '_extraction';
  }
}
