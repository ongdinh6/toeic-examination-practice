import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, LETTERS, type ExamGroup, type ExamItem, type ExamView, type Letter } from '../api'
import { cn } from '../cn'
import Passage, { MarkdownText } from '../components/Passage'
import ReportDialog from '../components/ReportDialog'
import { useCrumb } from '../crumbs'

function formatClock(totalSeconds: number) {
  const sign = totalSeconds < 0 ? '-' : ''
  const s = Math.abs(totalSeconds)
  const m = Math.floor(s / 60)
  return `${sign}${m}:${String(s % 60).padStart(2, '0')}`
}

function useRemainingSeconds(exam: ExamView | null) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(t)
  }, [])
  if (!exam?.timeLimitSeconds || exam.summary.status !== 'IN_PROGRESS') return null
  const deadline = new Date(exam.summary.createdAt).getTime() + exam.timeLimitSeconds * 1000
  return Math.round((deadline - now) / 1000)
}

export default function ExamPage() {
  const id = Number(useParams().id)
  const [exam, setExam] = useState<ExamView | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [gridOpen, setGridOpen] = useState(false)
  const remaining = useRemainingSeconds(exam)
  useCrumb(exam?.summary.title)

  useEffect(() => {
    api.exam(id).then(setExam).catch((e) => setError(e.message))
  }, [id])

  const items = useMemo(() => exam?.groups.flatMap((g) => g.questions) ?? [], [exam])
  const answered = items.filter((q) => q.choice).length

  if (error && !exam) return <p className="error-text">{error}</p>
  if (!exam) return <p className="muted">Đang tải…</p>

  const submitted = exam.summary.status === 'SUBMITTED'

  const choose = (q: ExamItem, choice: Letter) => {
    if (!exam.mine) return // the admin looking at a learner's exam
    const next = q.choice === choice ? null : choice
    // Update locally right away; the server call just persists it.
    setExam({
      ...exam,
      groups: exam.groups.map((g) => ({
        ...g,
        questions: g.questions.map((x) => (x.questionId === q.questionId ? { ...x, choice: next } : x)),
      })),
    })
    api.answer(exam.summary.id, q.questionId, next).catch((e) => setError(e.message))
  }

  const submit = async () => {
    const unanswered = items.length - answered
    const msg = unanswered > 0 ? `Còn ${unanswered} câu chưa làm. Nộp bài?` : 'Nộp bài?'
    if (!confirm(msg)) return
    setSubmitting(true)
    try {
      setExam(await api.submit(exam.summary.id))
      window.scrollTo({ top: 0 })
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setSubmitting(false)
    }
  }

  const clock = remaining !== null && (
    <div
      className={cn(
        'font-mono font-bold tabular-nums',
        remaining < 0 ? 'text-rose-600' : remaining < 300 ? 'text-amber-600' : 'text-slate-900 dark:text-white',
      )}
    >
      {remaining < 0 && <span className="mr-1 font-sans text-xs font-semibold">Quá giờ</span>}
      {formatClock(remaining)}
    </div>
  )

  const grid = (
    <div className="grid grid-cols-6 gap-1.5 sm:grid-cols-8 lg:grid-cols-5">
      {items.map((q) => (
        <a
          key={q.questionId}
          href={`#q${q.displayNumber}`}
          onClick={() => setGridOpen(false)}
          title={q.reported ? 'Đã báo lỗi' : undefined}
          className={cn(
            'relative rounded-md border py-1 text-center text-xs font-medium transition hover:border-indigo-400',
            submitted
              ? q.correct
                ? 'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950 dark:text-emerald-200'
                : q.choice
                  ? 'border-rose-300 bg-rose-50 text-rose-800 dark:border-rose-800 dark:bg-rose-950 dark:text-rose-200'
                  : 'border-dashed border-slate-300 text-slate-500 dark:border-slate-600'
              : q.choice
                ? 'border-indigo-500 bg-indigo-600 text-white'
                : 'border-slate-200 text-slate-600 dark:border-slate-700 dark:text-slate-300',
          )}
        >
          {q.displayNumber}
          {q.reported && <span className="absolute -top-1 -right-1 size-2 rounded-full bg-rose-500" />}
        </a>
      ))}
    </div>
  )

  const action = !exam.mine ? (
    <button type="button" className="btn w-full" onClick={() => history.back()}>
      ← Quay lại
    </button>
  ) : submitted ? (
    <Link to="/" className="btn w-full">
      Về trang chủ
    </Link>
  ) : (
    <button className="btn btn-primary w-full" onClick={submit} disabled={submitting}>
      {submitting ? 'Đang nộp…' : 'Nộp bài'}
    </button>
  )

  return (
    <div className="grid grid-cols-1 gap-6 pb-24 lg:grid-cols-[minmax(0,1fr)_260px] lg:pb-0">
      <div className="min-w-0 space-y-5">
        <h1 className="text-xl sm:text-2xl">{exam.summary.title}</h1>
        {!exam.mine && (
          <p className="rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-900 dark:bg-amber-950 dark:text-amber-200">
            Bạn đang xem bài làm của học viên (chỉ xem, không sửa được).
          </p>
        )}
        {error && <p className="error-text">{error}</p>}
        {submitted && <ScoreCard exam={exam} />}
        {exam.groups.map((g, i) => (
          <div key={g.groupId} className="space-y-3">
            {(i === 0 || exam.groups[i - 1].part !== g.part) && (
              <h2 className="flex items-center gap-2 pt-2 text-lg">
                <span className="badge badge-indigo text-sm">Part {g.part}</span>
              </h2>
            )}
            <GroupBlock group={g} examId={exam.summary.id} submitted={submitted} onChoose={choose} />
          </div>
        ))}
      </div>

      {/* Desktop: sticky side panel */}
      <aside className="card sticky top-20 hidden max-h-[calc(100vh-6rem)] space-y-4 overflow-y-auto !p-4 lg:block">
        {clock && <div className="text-center text-3xl">{clock}</div>}
        <div className="muted text-center text-sm">
          Đã làm <strong className="text-slate-900 dark:text-white">{answered}</strong>/{items.length}
        </div>
        {grid}
        {action}
      </aside>

      {/* Mobile: bottom bar with an expandable question grid */}
      <div className="fixed inset-x-0 bottom-0 z-40 border-t border-slate-200 bg-white/95 backdrop-blur lg:hidden dark:border-slate-800 dark:bg-slate-900/95">
        {gridOpen && <div className="max-h-[50vh] overflow-y-auto border-b border-slate-200 p-4 dark:border-slate-800">{grid}</div>}
        <div className="flex items-center gap-3 px-4 py-3">
          {clock && <div className="text-xl">{clock}</div>}
          <button className="btn btn-sm" onClick={() => setGridOpen(!gridOpen)}>
            {answered}/{items.length} câu {gridOpen ? '▾' : '▴'}
          </button>
          <div className="ml-auto w-32">{action}</div>
        </div>
      </div>
    </div>
  )
}

function ScoreCard({ exam }: { exam: ExamView }) {
  const { correctCount, totalCount } = exam.summary
  const pct = Math.round(((correctCount ?? 0) / totalCount) * 100)
  return (
    <div className="card flex flex-col gap-5 sm:flex-row sm:items-center">
      <div className="flex items-baseline gap-2">
        <span className="text-5xl font-bold text-indigo-600 dark:text-indigo-400">{correctCount}</span>
        <span className="muted text-xl">/ {totalCount}</span>
        <span className="badge badge-indigo ml-2">{pct}%</span>
      </div>
      <div className="grid flex-1 gap-2 sm:ml-6">
        {exam.partScores.map((p) => (
          <div key={p.part} className="flex items-center gap-3 text-sm">
            <span className="w-14 font-medium">Part {p.part}</span>
            <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
              <div className="h-full rounded-full bg-indigo-500" style={{ width: `${(p.correct / p.total) * 100}%` }} />
            </div>
            <span className="w-12 text-right tabular-nums">
              {p.correct}/{p.total}
            </span>
          </div>
        ))}
      </div>
    </div>
  )
}

function GroupBlock({
  group,
  examId,
  submitted,
  onChoose,
}: {
  group: ExamGroup
  examId: number
  submitted: boolean
  onChoose: (q: ExamItem, c: Letter) => void
}) {
  const [showPages, setShowPages] = useState(false)
  const questions = (
    <div className="divide-y divide-slate-100 dark:divide-slate-800">
      {group.questions.map((q) => (
        <QuestionBlock
          key={q.questionId}
          q={q}
          examId={examId}
          passage={group.rawPassage}
          submitted={submitted}
          onChoose={onChoose}
        />
      ))}
    </div>
  )
  const source = submitted && group.source && (
    <div className="mt-3 border-t border-slate-100 pt-3 text-xs dark:border-slate-800">
      <span className="muted">Nguồn: {group.source}</span>
      {group.questionFileId && group.pages.length > 0 && (
        <button className="btn-link ml-2 text-xs" onClick={() => setShowPages(!showPages)}>
          {showPages ? 'Ẩn trang gốc' : 'Xem trang gốc'}
        </button>
      )}
      {showPages &&
        group.pages.map((p) => (
          <img key={p} className="page-img" src={api.pageUrl(group.questionFileId!, p)} alt={`Trang ${p}`} />
        ))}
    </div>
  )

  if (!group.passage) {
    return (
      <div className="card !py-2">
        {questions}
        {source}
      </div>
    )
  }
  return (
    <div className="card grid grid-cols-1 gap-6 md:grid-cols-2">
      <div className="min-w-0 md:max-h-[75vh] md:overflow-y-auto md:border-r md:border-slate-100 md:pr-6 dark:md:border-slate-800">
        {group.title && <p className="muted mb-2 text-sm italic">{group.title}</p>}
        <Passage text={group.passage} />
      </div>
      <div className="min-w-0">
        {questions}
        {source}
      </div>
    </div>
  )
}

function QuestionBlock({
  q,
  examId,
  passage,
  submitted,
  onChoose,
}: {
  q: ExamItem
  examId: number
  passage: string | null
  submitted: boolean
  onChoose: (q: ExamItem, c: Letter) => void
}) {
  const [explanation, setExplanation] = useState(q.explanation)
  const [reporting, setReporting] = useState(false)
  const [reported, setReported] = useState(q.reported)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const explain = async () => {
    setLoading(true)
    setError(null)
    try {
      setExplanation((await api.explain(q.questionId)).explanation)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="scroll-mt-24 py-4" id={`q${q.displayNumber}`}>
      <div className="mb-3 flex items-start gap-2">
        <p className="flex-1 leading-relaxed">
          <span className="mr-1.5 font-semibold text-indigo-600 dark:text-indigo-400">{q.displayNumber}.</span>
          {q.prompt}
        </p>
        <button
          className={cn(
            'grid size-8 shrink-0 cursor-pointer place-items-center rounded-lg text-base transition',
            reported
              ? 'bg-rose-50 text-rose-600 dark:bg-rose-950'
              : 'text-slate-400 hover:bg-rose-50 hover:text-rose-600 dark:hover:bg-rose-950',
          )}
          onClick={() => setReporting(true)}
          title={reported ? 'Đã báo lỗi câu này — bấm để gửi thêm' : 'Báo lỗi câu hỏi'}
          aria-label="Báo lỗi câu hỏi"
        >
          ⚑
        </button>
      </div>
      {reporting && (
        <ReportDialog
          questionId={q.questionId}
          examId={examId}
          displayNumber={q.displayNumber}
          passage={passage}
          initial={{
            prompt: q.prompt,
            optionA: q.options.A ?? '',
            optionB: q.options.B ?? '',
            optionC: q.options.C ?? '',
            optionD: q.options.D ?? '',
            answer: q.answer ?? '',
          }}
          onClose={() => setReporting(false)}
          onSent={() => {
            setReporting(false)
            setReported(true)
          }}
        />
      )}
      <div className="grid grid-cols-1 gap-2">
        {LETTERS.map((letter) => {
          const chosen = q.choice === letter
          const correct = submitted && q.answer === letter
          const wrong = submitted && chosen && q.answer !== letter
          return (
            <button
              key={letter}
              disabled={submitted}
              onClick={() => onChoose(q, letter)}
              className={cn(
                'flex w-full items-start gap-3 rounded-xl border px-3 py-2.5 text-left text-sm transition',
                !submitted && 'cursor-pointer hover:border-indigo-300 hover:bg-indigo-50/50 dark:hover:bg-indigo-950/30',
                correct
                  ? 'border-emerald-400 bg-emerald-50 dark:border-emerald-700 dark:bg-emerald-950/60'
                  : wrong
                    ? 'border-rose-400 bg-rose-50 dark:border-rose-700 dark:bg-rose-950/60'
                    : chosen
                      ? 'border-indigo-500 bg-indigo-50 ring-1 ring-indigo-500 dark:bg-indigo-950/60'
                      : 'border-slate-200 dark:border-slate-700',
              )}
            >
              <span
                className={cn(
                  'grid size-6 shrink-0 place-items-center rounded-full text-xs font-bold',
                  correct
                    ? 'bg-emerald-600 text-white'
                    : wrong
                      ? 'bg-rose-600 text-white'
                      : chosen
                        ? 'bg-indigo-600 text-white'
                        : 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300',
                )}
              >
                {letter}
              </span>
              <span className="pt-0.5">{q.options[letter]}</span>
            </button>
          )
        })}
      </div>
      {submitted && (
        <div className="mt-3">
          {explanation ? (
            <div className="rounded-xl bg-indigo-50/70 px-4 py-1 dark:bg-indigo-950/40">
              <MarkdownText text={explanation} />
            </div>
          ) : (
            <button className="btn btn-sm" onClick={explain} disabled={loading}>
              {loading ? 'Đang tạo giải thích…' : '✨ Giải thích (AI)'}
            </button>
          )}
          {error && <span className="error-text ml-2">{error}</span>}
        </div>
      )}
    </div>
  )
}
