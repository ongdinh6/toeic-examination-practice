import { Link } from 'react-router-dom'
import type { Journal } from '../api'
import { cn } from '../cn'
import { fmt, fmtDate, scoreBadge } from '../format'

/** A learner's study journal: accuracy per Part, then every exam (newest first). */
export default function JournalView({ journal }: { journal: Journal }) {
  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,0.8fr)_minmax(0,1.2fr)]">
      <section className="card">
        <h2 className="text-lg">Độ chính xác theo Part</h2>
        <p className="muted mt-1 text-sm">Tính trên các bài đã nộp.</p>
        {journal.partScores.length === 0 ? (
          <p className="muted mt-4 text-sm">Chưa nộp bài nào.</p>
        ) : (
          <ul className="mt-4 space-y-4">
            {journal.partScores.map((p) => {
              const pct = p.total === 0 ? 0 : Math.round((100 * p.correct) / p.total)
              return (
                <li key={p.part}>
                  <div className="flex items-baseline justify-between text-sm">
                    <span className="font-medium">Part {p.part}</span>
                    <span className="tabular-nums">
                      {p.correct}/{p.total} <span className="muted">· {pct}%</span>
                    </span>
                  </div>
                  <div
                    className="mt-1.5 h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800"
                    role="progressbar"
                    aria-valuenow={pct}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-label={`Part ${p.part}`}
                  >
                    <div
                      className={cn(
                        'h-full rounded-full',
                        pct >= 80 ? 'bg-emerald-500' : pct >= 50 ? 'bg-amber-500' : 'bg-rose-500',
                      )}
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </section>

      <section className="card">
        <h2 className="text-lg">Lịch sử làm bài</h2>
        {journal.exams.length === 0 ? (
          <p className="muted mt-4 text-sm">Chưa có bài nào.</p>
        ) : (
          <ul className="mt-3 divide-y divide-slate-100 dark:divide-slate-800">
            {journal.exams.map((e) => {
              const pct = e.correctCount !== null ? Math.round((e.correctCount / e.totalCount) * 100) : null
              return (
                <li key={e.id} className="flex items-center gap-3 py-3">
                  <div className="min-w-0 flex-1">
                    <Link
                      to={`/exams/${e.id}`}
                      className="block font-medium break-words text-slate-900 hover:text-indigo-600 dark:text-white"
                    >
                      {e.title}
                    </Link>
                    <div className="muted text-xs">
                      {fmt(e.createdAt)}
                      {e.submittedAt && ` · nộp ${fmt(e.submittedAt)}`}
                    </div>
                  </div>
                  {pct !== null ? (
                    <span className={cn('badge', scoreBadge(pct))}>
                      {e.correctCount}/{e.totalCount}
                    </span>
                  ) : (
                    <span className="badge badge-indigo">Đang làm</span>
                  )}
                </li>
              )
            })}
          </ul>
        )}
      </section>
    </div>
  )
}

/** Four headline numbers about an account's practice. */
export function StatTiles({
  examCount,
  submittedCount,
  averagePercent,
  lastExamAt,
}: {
  examCount: number
  submittedCount: number
  averagePercent: number | null
  lastExamAt: string | null
}) {
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      {(
        [
          ['Bài đã tạo', String(examCount)],
          ['Bài đã nộp', String(submittedCount)],
          ['Điểm trung bình', averagePercent === null ? '—' : `${averagePercent}%`],
          ['Làm bài gần nhất', fmtDate(lastExamAt)],
        ] as const
      ).map(([label, value]) => (
        <div key={label} className="rounded-xl bg-slate-50 p-3 dark:bg-slate-800/60">
          <dt className="muted text-xs">{label}</dt>
          <dd className="mt-1 text-lg font-semibold tabular-nums">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
