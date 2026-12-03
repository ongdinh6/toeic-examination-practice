import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, type BookView, type ExamMode, type ExamSummary } from '../api'
import { useAuth } from '../auth'
import { cn } from '../cn'
import MistakesReminder from '../components/MistakesReminder'
import { ExamFormSkeleton, ExamListSkeleton } from '../components/Skeleton'

const PART_DEFAULT_COUNT: Record<number, number> = { 5: 30, 6: 16, 7: 20 }
const PARTS = [
  { part: 5, name: 'Part 5', desc: 'Điền câu' },
  { part: 6, name: 'Part 6', desc: 'Điền đoạn văn' },
  { part: 7, name: 'Part 7', desc: 'Đọc hiểu' },
]

export default function Home() {
  const navigate = useNavigate()
  const { me } = useAuth()
  /** null while loading */
  const [books, setBooks] = useState<BookView[] | null>(null)
  const [exams, setExams] = useState<ExamSummary[] | null>(null)
  const [mode, setMode] = useState<ExamMode>('FULL_READING')
  const [part, setPart] = useState(5)
  const [count, setCount] = useState(30)
  const [bookIds, setBookIds] = useState<number[]>([])
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const [examsError, setExamsError] = useState<string | null>(null)

  const loadExams = () => {
    api.exams().then(setExams).catch((e) => setExamsError(e.message))
  }
  useEffect(() => {
    api.books().then(setBooks).catch((e) => setError(e.message))
    loadExams()
  }, [])

  const usable = (books ?? []).filter((b) => b.tests.some((t) => t.status === 'PUBLISHED'))

  const create = async () => {
    setBusy(true)
    setError(null)
    try {
      const exam = await api.createExam(
        mode === 'FULL_READING' ? { mode, bookIds } : { mode, part, questionCount: count, bookIds },
      )
      navigate(`/exams/${exam.id}`)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const remove = async (id: number) => {
    if (!confirm('Xóa bài làm này?')) return
    await api.deleteExam(id)
    loadExams()
  }

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
      <div className="empty:hidden lg:col-span-2">
        {/* Remounted when an exam is deleted, because its mistakes go with it. */}
        <MistakesReminder key={exams?.length} />
      </div>
      <section className="card">
        <h2 className="text-xl">Tạo đề mới</h2>
        <p className="muted mt-1 text-sm">
          Câu hỏi được bốc ngẫu nhiên từ các đề đã publish và trộn giữa các bộ đề. Câu bạn chưa làm được ưu tiên, xen
          kẽ với các câu bạn từng làm sai.
        </p>

        {books === null ? (
          !error && <ExamFormSkeleton />
        ) : usable.length === 0 ? (
          <p className="mt-6 rounded-xl bg-amber-50 p-4 text-sm text-amber-900 dark:bg-amber-950 dark:text-amber-200">
            {me?.role === 'ADMIN' ? (
              <>
                Chưa có đề nào được publish. Vào{' '}
                <Link to="/library" className="font-medium underline">
                  Thư viện đề
                </Link>{' '}
                để import và duyệt đề.
              </>
            ) : (
              'Chưa có đề nào để luyện. Hãy quay lại sau.'
            )}
          </p>
        ) : (
          <div className="mt-6 space-y-5">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {(
                [
                  ['FULL_READING', 'Full Reading', 'Part 5–7 · 100 câu · 75 phút'],
                  ['PART', 'Luyện theo Part', 'Chọn Part và số câu'],
                ] as const
              ).map(([value, name, desc]) => (
                <button
                  key={value}
                  onClick={() => setMode(value)}
                  className={cn(
                    'cursor-pointer rounded-xl border-2 p-4 text-left transition',
                    mode === value
                      ? 'border-indigo-600 bg-indigo-50 dark:bg-indigo-950/50'
                      : 'border-slate-200 hover:border-slate-300 dark:border-slate-700',
                  )}
                >
                  <div className="font-semibold">{name}</div>
                  <div className="muted text-sm">{desc}</div>
                </button>
              ))}
            </div>

            {mode === 'PART' && (
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-[1fr_140px]">
                <div className="grid grid-cols-3 gap-2">
                  {PARTS.map((p) => (
                    <button
                      key={p.part}
                      onClick={() => {
                        setPart(p.part)
                        setCount(PART_DEFAULT_COUNT[p.part])
                      }}
                      className={cn(
                        'cursor-pointer rounded-lg border px-2 py-2 text-center text-sm transition',
                        part === p.part
                          ? 'border-indigo-600 bg-indigo-600 text-white'
                          : 'border-slate-300 hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800',
                      )}
                    >
                      <div className="font-semibold">{p.name}</div>
                      <div className={cn('text-xs', part === p.part ? 'text-indigo-100' : 'muted')}>{p.desc}</div>
                    </button>
                  ))}
                </div>
                <label className="label">
                  Số câu (tối thiểu)
                  <input
                    className="field"
                    type="number"
                    min={1}
                    max={200}
                    value={count}
                    onChange={(e) => setCount(Number(e.target.value))}
                  />
                </label>
              </div>
            )}

            <fieldset>
              <legend className="mb-2 text-sm font-medium text-slate-700 dark:text-slate-300">
                Bộ sách <span className="muted font-normal">(để trống = tất cả)</span>
              </legend>
              <div className="flex flex-wrap gap-2">
                {usable.map((b) => {
                  const on = bookIds.includes(b.id)
                  return (
                    <label
                      key={b.id}
                      className={cn(
                        'flex cursor-pointer items-center gap-2 rounded-full border px-3 py-1.5 text-sm transition',
                        on
                          ? 'border-indigo-600 bg-indigo-50 text-indigo-800 dark:bg-indigo-950 dark:text-indigo-200'
                          : 'border-slate-300 dark:border-slate-700',
                      )}
                    >
                      <input
                        type="checkbox"
                        className="size-4 accent-indigo-600"
                        checked={on}
                        onChange={(e) =>
                          setBookIds(e.target.checked ? [...bookIds, b.id] : bookIds.filter((id) => id !== b.id))
                        }
                      />
                      {b.name}
                      <span className="muted text-xs">
                        {b.tests.filter((t) => t.status === 'PUBLISHED').length} đề
                      </span>
                    </label>
                  )
                })}
              </div>
            </fieldset>

            <button className="btn btn-primary w-full py-3 text-base sm:w-auto" onClick={create} disabled={busy}>
              {busy ? 'Đang tạo…' : 'Bắt đầu làm bài →'}
            </button>
          </div>
        )}
        {error && <p className="error-text mt-4">{error}</p>}
      </section>

      <section className="card">
        <h2 className="text-xl">Lịch sử làm bài</h2>
        {examsError && <p className="error-text mt-4">{examsError}</p>}
        {exams === null ? (
          !examsError && <ExamListSkeleton />
        ) : exams.length === 0 ? (
          <p className="muted mt-4 text-sm">Chưa có bài nào.</p>
        ) : (
          <ul className="mt-4 divide-y divide-slate-100 dark:divide-slate-800">
            {exams.map((e) => {
              const pct = e.correctCount !== null ? Math.round((e.correctCount / e.totalCount) * 100) : null
              return (
                <li key={e.id} className="flex items-center gap-3 py-3">
                  <div className="min-w-0 flex-1">
                    <Link
                      to={`/exams/${e.id}`}
                      className="block truncate font-medium text-slate-900 hover:text-indigo-600 dark:text-white"
                    >
                      {e.title}
                    </Link>
                    <div className="muted text-xs">{new Date(e.createdAt).toLocaleString('vi-VN')}</div>
                  </div>
                  {e.status === 'SUBMITTED' ? (
                    <span
                      className={cn(
                        'badge',
                        pct! >= 80 ? 'badge-green' : pct! >= 50 ? 'badge-amber' : 'badge-red',
                      )}
                    >
                      {e.correctCount}/{e.totalCount}
                    </span>
                  ) : (
                    <span className="badge badge-indigo">Đang làm</span>
                  )}
                  <button className="btn-link-danger text-xs" onClick={() => remove(e.id)} aria-label="Xóa bài làm">
                    Xóa
                  </button>
                </li>
              )
            })}
          </ul>
        )}
      </section>
    </div>
  )
}
