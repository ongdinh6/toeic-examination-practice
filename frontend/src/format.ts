export const fmt = (iso: string | null) => (iso ? new Date(iso).toLocaleString('vi-VN') : '—')
export const fmtDate = (iso: string | null) => (iso ? new Date(iso).toLocaleDateString('vi-VN') : '—')
export const scoreBadge = (pct: number) => (pct >= 80 ? 'badge-green' : pct >= 50 ? 'badge-amber' : 'badge-red')
