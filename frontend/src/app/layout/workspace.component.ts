import {
  Component,
  ElementRef,
  HostListener,
  OnInit,
  Renderer2,
  ViewChild,
  inject
} from '@angular/core';

import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs/operators';
import { CommonModule } from '@angular/common';
import { DomSanitizer, SafeHtml, SafeResourceUrl } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';

import {
  ActivityItem,
  ApiService,
  ChatCitation,
  DailyActivity,
  DocumentVersion,
  Member,
  NexusDocument,
  OverviewData,
  SearchResult
} from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { ApprovalsPanelComponent } from '../features/approvals-panel.component';
import { errMsg, initialsOf, timeAgo } from '../core/ui';

interface ChatMessage {
  role: 'user' | 'assistant';
  text: string;
  html?: string;
  citations?: ChatCitation[];
  mode?: string;
  model?: string;
  ms?: number;
  isError?: boolean;
}

interface SearchView extends SearchResult {
  html: SafeHtml;
}

const WELCOME: ChatMessage = {
  role: 'assistant',
  text: 'Hi, I’m Nexus. Ask me anything about the documents in your workspace — payment terms, renewal dates, differences between versions. I answer only from your documents and show the passages I used.',
  html: ''
};

@Component({
  selector: 'nexus-workspace',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterOutlet, ApprovalsPanelComponent],
  templateUrl: './workspace.component.html'
})
export class WorkspaceComponent implements OnInit {
  private api = inject(ApiService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private sanitizer = inject(DomSanitizer);
  private renderer = inject(Renderer2);

  @ViewChild('docActionMenu')
  set docActionMenuElement(ref: ElementRef<HTMLElement> | undefined) {
    // Move the menu to body so ancestor overflow does not clip it.
    if (ref && typeof document !== 'undefined' && ref.nativeElement.parentElement !== document.body) {
      this.renderer.appendChild(document.body, ref.nativeElement);
    }
  }

  @ViewChild('chatScroll') chatScroll?: ElementRef<HTMLElement>;

  active = 'Overview';
  dark = localStorage.getItem('nexus-theme') === 'dark';
  mobileNav = false;
  profileOpen = false;
  bellOpen = false;
  modal = '';

  profileNameDraft = '';
  profileSaving = false;
  toast = '';
  private toastTimer?: ReturnType<typeof setTimeout>;

  globalQuery = '';
  search = '';
  docFilter = 'All';
  dragOver = false;

  selectedDoc: NexusDocument | null = null;
  openDocMenu = '';
  docVersions: DocumentVersion[] = [];

  previewUrl: SafeResourceUrl | null = null;
  previewLoading = false;

  summaryText = '';
  summaryHtml: SafeHtml = '';
  summaryMode = '';
  summaryLoading = false;
  summaryError = '';

  renameValue = '';
  permissionLevel = 'Workspace';
  permissionRoles = 'Workspace member, Workspace administrator';
  docBusy = false;

  docMenuPosition: { top: string; left: string } = { top: '0px', left: '0px' };
  actionDoc: NexusDocument | null = null;

  profile = {
    name: this.auth.user?.name || 'Workspace member',
    role: this.auth.user?.role || 'Contributor',
    email: this.auth.user?.email || ''
  };

  docs: NexusDocument[] = [];
  members: Member[] = [];
  overview: OverviewData | null = null;
  activities: ActivityItem[] = [];

  overviewLoading = false;
  overviewError = '';
  documentsError = '';
  uploading = 0;

  // knowledge search
  searchQuery = '';
  searchType = 'All';
  searchResults: SearchView[] = [];
  searchBusy = false;
  searchError = '';
  searched = false;

  // assistant
  chat: ChatMessage[] = this.loadChat();
  chatInput = '';
  chatBusy = false;
  scopeIds = new Set<string>();
  aiStatus: { configured: boolean; model: string; reachable: boolean } | null = null;
  suggestions: string[] = [];

  nav = [
    { label: 'Overview', icon: '◫', group: 'WORKSPACE' },
    { label: 'Documents', icon: '▤' },
    { label: 'AI Assistant', icon: '✧' },
    { label: 'Knowledge Search', icon: '⌕' },
    { label: 'Document Compare', icon: '⇄' },
    { label: 'Data Extraction', icon: '▦' },
    { label: 'Workflows', icon: '⌘' },
    { label: 'AI Agents', icon: '◇', group: 'AUTOMATION' },
    { label: 'Integrations & MCP', icon: '⌁' },
    { label: 'Administration', icon: '⚙', group: 'GOVERNANCE' }
  ];

  private readonly paths: Record<string, string> = {
    'Overview': 'overview',
    'Documents': 'documents',
    'AI Assistant': 'assistant',
    'Knowledge Search': 'knowledge-search',
    'Document Compare': 'compare',
    'Data Extraction': 'extraction',
    'Workflows': 'workflows',
    'AI Agents': 'agents',
    'Integrations & MCP': 'integrations',
    'Administration': 'administration'
  };

  ago = timeAgo;
  ini = initialsOf;

  ngOnInit(): void {
    this.applyTheme();
    this.onNavigated(this.router.url);

    this.router.events
      .pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd))
      .subscribe(event => this.onNavigated(event.urlAfterRedirects));

    this.loadOverview();
    this.loadDocuments();
    this.api.members().subscribe({ next: m => (this.members = m) });
    this.api.assistantStatus().subscribe({ next: s => (this.aiStatus = s) });
  }

  private onNavigated(url: string): void {
    const tree = this.router.parseUrl(url);
    this.active = this.labelFromUrl(url);
    this.mobileNav = false;
    this.bellOpen = false;

    if (this.active === 'Overview') this.loadOverview();
    if (this.active === 'Documents') this.loadDocuments();
    if (this.active === 'AI Assistant') this.scrollChat();

    const q = tree.queryParams['q'];
    if (this.active === 'Knowledge Search' && typeof q === 'string' && q.trim() && q !== this.searchQuery) {
      this.searchQuery = q;
      this.runSearch();
    }
  }

  // ---------- derived view state ----------

  get filteredDocs(): NexusDocument[] {
    const q = this.search.toLowerCase();
    return this.docs.filter(d => (this.docFilter === 'All' || d.status === this.docFilter) && d.title.toLowerCase().includes(q));
  }

  get greeting(): string {
    const h = new Date().getHours();
    return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
  }

  get pageTitle(): string {
    return this.active === 'Overview' ? this.greeting + ', ' + this.profile.name.split(' ')[0] : this.active;
  }

  /** Pages rendered inside the router outlet rather than by this component. */
  get routedPage(): boolean {
    return ['Document Compare', 'Data Extraction', 'Workflows', 'AI Agents', 'Integrations & MCP', 'Administration'].includes(this.active);
  }

  get storagePercent(): number {
    if (!this.overview?.storageQuotaBytes) return 0;
    const p = (this.overview.storageBytesUsed / this.overview.storageQuotaBytes) * 100;
    return p > 0 && p < 1 ? 1 : Math.min(100, Math.round(p));
  }

  get chartMax(): number {
    return Math.max(1, ...(this.overview?.documentActivity || []).map(x => x.documentsProcessed));
  }

  get chartBars(): DailyActivity[] {
    return this.overview?.documentActivity || [];
  }

  get chartLabels(): DailyActivity[] {
    const bars = this.chartBars;
    if (!bars.length) return [];
    return [bars[0], bars[7], bars[14], bars[21], bars[bars.length - 1]].filter((item): item is DailyActivity => Boolean(item));
  }

  get readableDocCount(): number {
    return this.docs.filter(d => d.status === 'Indexed').length;
  }

  // ---------- navigation ----------

  selectPage(page: string): void {
    this.mobileNav = false;
    this.profileOpen = false;
    this.router.navigateByUrl('/' + (this.paths[page] || 'overview'));
  }

  goTo(path: string, queryParams?: Record<string, string>): void {
    this.closeDocMenu();
    this.router.navigate(['/' + path], { queryParams });
  }

  private labelFromUrl(url: string): string {
    const path = url.split('?')[0].replace(/^\//, '').split('/')[0];
    const entry = Object.entries(this.paths).find(([, p]) => p === path);
    return entry ? entry[0] : 'Overview';
  }

  submitGlobalSearch(): void {
    const q = this.globalQuery.trim();
    if (q.length < 2) return;
    this.searchQuery = '';
    this.router.navigate(['/knowledge-search'], { queryParams: { q } });
  }

  // ---------- overview ----------

  loadOverview(): void {
    this.overviewLoading = true;
    this.overviewError = '';

    this.api.overview().subscribe({
      next: data => {
        this.overview = data;
        this.activities = data.recentActivities || [];
        this.overviewLoading = false;
      },
      error: err => {
        this.overviewLoading = false;
        this.overviewError = err?.status === 0
          ? 'We couldn’t connect to the workspace service. Check that the backend is running and try again.'
          : 'The dashboard request failed. Check the backend logs.';
      }
    });
  }

  // ---------- theme, profile, global handlers ----------

  toggleTheme(): void {
    this.dark = !this.dark;
    localStorage.setItem('nexus-theme', this.dark ? 'dark' : 'light');
    this.applyTheme();
  }

  applyTheme(): void {
    document.documentElement.dataset['theme'] = this.dark ? 'dark' : 'light';
  }

  toggleProfile(): void {
    this.profileOpen = !this.profileOpen;
    this.bellOpen = false;
  }

  closeProfile(): void {
    this.profileOpen = false;
  }

  toggleBell(event: MouseEvent): void {
    event.stopPropagation();
    this.bellOpen = !this.bellOpen;
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.profileOpen = false;
    this.mobileNav = false;
    this.bellOpen = false;
    this.modal = '';
    this.closeDocMenu();
  }

  @HostListener('document:click')
  onDocumentClick(): void {
    this.closeDocMenu();
    this.bellOpen = false;
  }

  @HostListener('window:resize')
  onWindowResize(): void {
    this.closeDocMenu();
  }

  editProfile(): void {
    this.profileNameDraft = this.profile.name;
    this.modal = 'profile-edit';
  }

  saveProfile(): void {
    const name = this.profileNameDraft.trim();
    if (!name || this.profileSaving) return;
    this.profileSaving = true;

    this.api.updateProfile(name).subscribe({
      next: r => {
        this.auth.save(r);
        this.profile = { ...this.profile, name: r.user.name };
        this.profileSaving = false;
        this.modal = '';
        this.toastMsg('Profile updated');
        this.api.members().subscribe(m => (this.members = m));
        this.loadDocuments();
      },
      error: e => {
        this.profileSaving = false;
        this.toastMsg(errMsg(e, 'Profile update failed. Please retry.'));
      }
    });
  }

  // ---------- documents ----------

  loadDocuments(): void {
    this.documentsError = '';
    this.api.documents().subscribe({
      next: d => {
        this.docs = d;
        this.buildSuggestions();
      },
      error: e => {
        this.docs = [];
        this.documentsError = errMsg(e, 'Unable to load documents from the API.');
      }
    });
  }

  toggleDocMenu(d: NexusDocument, event: MouseEvent): void {
    event.stopPropagation();
    if (this.openDocMenu === d.id) {
      this.closeDocMenu();
      return;
    }

    const rect = (event.currentTarget as HTMLElement).getBoundingClientRect();
    const edge = 12;
    const gap = 8;
    const menuWidth = Math.min(248, window.innerWidth - edge * 2);
    const menuHeight = Math.min(420, window.innerHeight - edge * 2);
    const below = window.innerHeight - rect.bottom - edge - gap;
    const above = rect.top - edge - gap;
    const openAbove = below < Math.min(menuHeight, 400) && above > below;

    let top = openAbove ? rect.top - gap - menuHeight : rect.bottom + gap;
    top = Math.max(edge, Math.min(top, window.innerHeight - menuHeight - edge));

    let left = rect.right - menuWidth;
    if (left < edge) left = Math.max(edge, Math.min(rect.left, window.innerWidth - menuWidth - edge));
    left = Math.max(edge, Math.min(left, window.innerWidth - menuWidth - edge));

    this.docMenuPosition = { top: `${Math.round(top)}px`, left: `${Math.round(left)}px` };
    this.actionDoc = d;
    this.openDocMenu = d.id;
  }

  closeDocMenu(): void {
    this.openDocMenu = '';
    this.actionDoc = null;
  }

  openPreviewById(id: string): void {
    const d = this.docs.find(x => x.id === id);
    if (d) this.openPreview(d);
    else this.toastMsg('That document is not available in your library.');
  }

  openPreview(d: NexusDocument): void {
    this.selectedDoc = d;
    this.previewUrl = null;
    this.previewLoading = true;
    this.modal = 'doc-preview';
    this.closeDocMenu();

    this.api.documentContent(d.id).subscribe({
      next: blob => {
        this.previewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(URL.createObjectURL(blob));
        this.previewLoading = false;
      },
      error: () => {
        this.previewLoading = false;
        this.toastMsg('Unable to load document preview.');
      }
    });
  }

  closePreview(): void {
    this.modal = '';
    this.previewUrl = null;
  }

  downloadDocument(d: NexusDocument): void {
    this.api.documentContent(d.id, true).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = d.title;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.toastMsg('Download failed. Please retry.')
    });
    this.closeDocMenu();
  }

  openSummary(d: NexusDocument): void {
    this.selectedDoc = d;
    this.summaryText = '';
    this.summaryError = '';
    this.summaryMode = '';
    this.summaryLoading = true;
    this.modal = 'doc-summary';
    this.closeDocMenu();

    this.api.summarizeDocument(d.id).subscribe({
      next: s => {
        this.summaryText = s.summary;
        this.summaryHtml = this.sanitizer.bypassSecurityTrustHtml(this.format(s.summary));
        this.summaryMode = s.mode === 'ai' ? 'AI summary · ' + (s.model || '') : s.mode === 'extractive' ? 'Key sentences (AI model not available)' : '';
        this.summaryLoading = false;
      },
      error: e => {
        this.summaryLoading = false;
        this.summaryError = errMsg(e, 'Could not summarize this document.');
      }
    });
  }

  askAboutDocument(d: NexusDocument): void {
    this.scopeIds = new Set([d.id]);
    this.chatInput = 'Summarize the key terms in ' + d.title;
    this.closeDocMenu();
    this.selectPage('AI Assistant');
  }

  openRename(d: NexusDocument): void {
    this.selectedDoc = d;
    this.renameValue = d.title;
    this.modal = 'doc-rename';
    this.closeDocMenu();
  }

  saveRename(): void {
    if (!this.selectedDoc || !this.renameValue.trim()) return;
    this.docBusy = true;

    this.api.renameDocument(this.selectedDoc.id, this.renameValue.trim()).subscribe({
      next: updated => {
        this.docs = this.docs.map(x => (x.id === updated.id ? updated : x));
        this.docBusy = false;
        this.modal = '';
        this.toastMsg('Document renamed');
        this.loadOverview();
      },
      error: e => {
        this.docBusy = false;
        this.toastMsg(errMsg(e, 'Rename failed.'));
      }
    });
  }

  confirmDelete(d: NexusDocument): void {
    this.selectedDoc = d;
    this.modal = 'doc-delete';
    this.closeDocMenu();
  }

  deleteSelectedDocument(): void {
    if (!this.selectedDoc) return;
    this.docBusy = true;
    const id = this.selectedDoc.id;

    this.api.deleteDocument(id).subscribe({
      next: () => {
        this.docs = this.docs.filter(x => x.id !== id);
        this.scopeIds.delete(id);
        this.docBusy = false;
        this.modal = '';
        this.toastMsg('Document deleted');
        this.loadOverview();
      },
      error: e => {
        this.docBusy = false;
        this.modal = '';
        this.toastMsg(errMsg(e, 'Delete failed.'));
      }
    });
  }

  openVersions(d: NexusDocument): void {
    this.selectedDoc = d;
    this.docVersions = [];
    this.modal = 'doc-versions';
    this.closeDocMenu();

    this.api.documentVersions(d.id).subscribe({
      next: v => (this.docVersions = v),
      error: e => this.toastMsg(errMsg(e, 'Unable to load version history.'))
    });
  }

  uploadNewVersion(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (!this.selectedDoc || !input.files?.length) return;
    const file = input.files[0];
    this.docBusy = true;

    this.api.uploadDocumentVersion(this.selectedDoc.id, file).subscribe({
      next: updated => {
        this.docs = this.docs.map(x => (x.id === updated.id ? updated : x));
        this.selectedDoc = updated;
        this.docBusy = false;
        this.toastMsg('New version uploaded');
        this.openVersions(updated);
        this.loadOverview();
      },
      error: e => {
        this.docBusy = false;
        this.toastMsg(errMsg(e, 'Version upload failed.'));
      }
    });

    input.value = '';
  }

  openPermissions(d: NexusDocument): void {
    this.selectedDoc = d;
    this.permissionLevel = d.accessLevel || 'Workspace';
    this.permissionRoles = (d.allowedRoles || ['Workspace member']).join(', ');
    this.modal = 'doc-permissions';
    this.closeDocMenu();
  }

  savePermissions(): void {
    if (!this.selectedDoc) return;
    const roles = this.permissionRoles.split(',').map(x => x.trim()).filter(Boolean);
    this.docBusy = true;

    this.api.updateDocumentPermissions(this.selectedDoc.id, this.permissionLevel, roles).subscribe({
      next: updated => {
        this.docs = this.docs.map(x => (x.id === updated.id ? updated : x));
        this.selectedDoc = updated;
        this.docBusy = false;
        this.toastMsg('Access settings saved');
      },
      error: e => {
        this.docBusy = false;
        this.toastMsg(errMsg(e, 'Could not save access settings.'));
      }
    });
  }

  onModalBackdrop(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      if (this.modal === 'doc-preview') this.closePreview();
      else this.modal = '';
    }
  }

  // ---------- upload ----------

  onFiles(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (!input.files?.length) return;
    this.uploadFiles(Array.from(input.files));
    input.value = '';
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver = false;
    const files = Array.from(event.dataTransfer?.files || []);
    if (files.length) this.uploadFiles(files);
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragOver = true;
  }

  private uploadFiles(files: File[]): void {
    this.uploading += files.length;
    let done = 0;
    const finish = (): void => {
      this.uploading--;
      done++;
      if (done === files.length) {
        this.loadDocuments();
        this.loadOverview();
      }
    };

    files.forEach(file => {
      this.api.upload(file).subscribe({
        next: doc => {
          this.docs = [doc, ...this.docs];
          this.toastMsg(file.name + ' uploaded' + (doc.status === 'Review' ? ' — no readable text found, marked for review' : ''));
        },
        error: e => {
          this.toastMsg(errMsg(e, 'Upload failed for ' + file.name + '. Check the file type and size (max 25 MB).'));
          finish();
        },
        complete: finish
      });
    });
  }

  // ---------- knowledge search ----------

  runSearch(): void {
    const q = this.searchQuery.trim();
    if (q.length < 2) return;

    this.searchBusy = true;
    this.searchError = '';
    this.searched = true;

    this.api.search(q, this.searchType).subscribe({
      next: r => {
        this.searchResults = r.map(x => ({ ...x, html: this.highlight(x.excerpt, x.terms) }));
        this.searchBusy = false;
      },
      error: e => {
        this.searchResults = [];
        this.searchBusy = false;
        this.searchError = errMsg(e, 'Search failed. Check the backend and uploaded file text.');
      }
    });
  }

  private escape(s: string): string {
    return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  private highlight(text: string, terms: string[]): SafeHtml {
    let html = this.escape(text);
    const parts = terms.filter(t => t.length > 1).map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
    if (parts.length) {
      html = html.replace(new RegExp('(' + parts.join('|') + ')', 'gi'), '<mark>$1</mark>');
    }
    return this.sanitizer.bypassSecurityTrustHtml(html);
  }

  // ---------- assistant ----------

  private chatKey(): string {
    return 'nexus-chat-' + (this.auth.user?.id || 'anon');
  }

  private loadChat(): ChatMessage[] {
    try {
      const saved = JSON.parse(sessionStorage.getItem('nexus-chat-' + (this.auth.user?.id || 'anon')) || 'null') as ChatMessage[] | null;
      if (saved?.length) return saved;
    } catch { /* ignore corrupt storage */ }
    return [{ ...WELCOME, html: this.format(WELCOME.text) }];
  }

  private persistChat(): void {
    sessionStorage.setItem(this.chatKey(), JSON.stringify(this.chat.slice(-40)));
  }

  /** Minimal, safe markdown: **bold**, "- " / "* " bullets and [n] source markers. */
  format(text: string): string {
    return this.escape(text)
      .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
      .replace(/^[ \t]*[-*•][ \t]+/gm, '• ')
      .replace(/\[(\d+)\]/g, '<sup class="cite">$1</sup>');
  }

  private htmlCache = new WeakMap<ChatMessage, SafeHtml>();

  /** Cached per message so the template binding keeps a stable reference between change-detection passes. */
  chatHtml(m: ChatMessage): SafeHtml {
    let safe = this.htmlCache.get(m);
    if (!safe) {
      safe = this.sanitizer.bypassSecurityTrustHtml(m.html ?? this.format(m.text));
      this.htmlCache.set(m, safe);
    }
    return safe;
  }

  toggleScope(id: string): void {
    if (this.scopeIds.has(id)) this.scopeIds.delete(id);
    else this.scopeIds.add(id);
  }

  clearScope(): void {
    this.scopeIds.clear();
  }

  private buildSuggestions(): void {
    const first = this.docs[0];
    this.suggestions = [
      first ? 'Summarize ' + first.title : 'What can you do?',
      'What are the payment terms?',
      'List important dates and amounts',
      'What changed between the versions?'
    ];
  }

  newConversation(): void {
    this.chat = [{ ...WELCOME, html: this.format(WELCOME.text) }];
    this.persistChat();
  }

  useSuggestion(text: string): void {
    this.chatInput = text;
    this.sendChat();
  }

  onChatEnter(event: Event): void {
    const e = event as KeyboardEvent;
    if (e.shiftKey) return; // Shift+Enter inserts a newline
    e.preventDefault();
    this.sendChat();
  }

  sendChat(): void {
    const q = this.chatInput.trim();
    if (!q || this.chatBusy) return;

    const history = this.chat.filter(m => !m.isError).slice(-6).map(m => ({ role: m.role, content: m.text }));
    this.chat.push({ role: 'user', text: q });
    this.chatInput = '';
    this.chatBusy = true;
    this.persistChat();
    this.scrollChat();

    this.api.chat(q, history, [...this.scopeIds]).subscribe({
      next: r => {
        this.chat.push({
          role: 'assistant',
          text: r.answer,
          html: this.format(r.answer),
          citations: r.citations || [],
          mode: r.mode,
          model: r.model,
          ms: r.elapsedMs
        });
        this.chatBusy = false;
        this.persistChat();
        this.scrollChat();
        this.loadOverview();
      },
      error: e => {
        this.chatBusy = false;
        const msg = errMsg(e, 'The assistant request failed. Please try again.');
        this.chat.push({ role: 'assistant', text: msg, html: this.escape(msg), isError: true });
        this.persistChat();
        this.scrollChat();
      }
    });
  }

  copyMessage(m: ChatMessage): void {
    navigator.clipboard?.writeText(m.text).then(() => this.toastMsg('Copied to clipboard'));
  }

  private scrollChat(): void {
    setTimeout(() => {
      const el = this.chatScroll?.nativeElement;
      if (el) el.scrollTop = el.scrollHeight;
    }, 30);
  }

  // ---------- misc ----------

  logout(): void {
    sessionStorage.removeItem(this.chatKey());
    this.auth.logout();
    this.router.navigateByUrl('/login');
  }

  toastMsg(message: string): void {
    this.toast = message;
    clearTimeout(this.toastTimer);
    this.toastTimer = setTimeout(() => (this.toast = ''), 3200);
  }

  trackByDate(_index: number, item: DailyActivity): string {
    return item.date;
  }

  fmtSize(bytes: number): string {
    return bytes > 1048576 ? (bytes / 1048576).toFixed(1) + ' MB' : Math.max(1, Math.round(bytes / 1024)) + ' KB';
  }

  fmtStorage(bytes: number): string {
    if (bytes >= 1073741824) return (bytes / 1073741824).toFixed(1) + ' GB';
    if (bytes >= 1048576) return (bytes / 1048576).toFixed(1) + ' MB';
    return (bytes / 1024).toFixed(0) + ' KB';
  }

  initials(name: string): string {
    return initialsOf(name);
  }
}
