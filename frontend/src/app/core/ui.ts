/** Small presentation helpers shared by the feature pages. */

export function timeAgo(iso?: string | null): string {
  if (!iso) return '—';
  const diff = Date.now() - new Date(iso).getTime();
  const s = Math.round(diff / 1000);
  if (s < 45) return 'just now';
  const m = Math.round(s / 60);
  if (m < 60) return `${m} min ago`;
  const h = Math.round(m / 60);
  if (h < 24) return `${h} h ago`;
  const d = Math.round(h / 24);
  if (d < 30) return `${d} d ago`;
  return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
}

export function downloadText(filename: string, text: string, mime = 'text/plain'): void {
  const url = URL.createObjectURL(new Blob([text], { type: mime + ';charset=utf-8' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export function errMsg(e: unknown, fallback: string): string {
  const err = e as { error?: { message?: string }; status?: number };
  if (err?.status === 0) return 'Cannot reach the Nexus API. Check that the backend is running on port 8081.';
  return err?.error?.message || fallback;
}

export function statusTone(status: string): string {
  switch (status) {
    case 'Completed': case 'Approved': case 'Verified': case 'Connected': case 'Indexed': return 'ok';
    case 'Awaiting approval': case 'Pending': case 'Needs review': case 'Review': case 'Needs setup': return 'warn';
    case 'Failed': case 'Rejected': return 'bad';
    case 'Running': case 'Processing': return 'info';
    default: return 'muted';
  }
}

export function initialsOf(name: string): string {
  return (name || '?').split(' ').filter(Boolean).map(x => x[0]).join('').slice(0, 2).toUpperCase();
}
