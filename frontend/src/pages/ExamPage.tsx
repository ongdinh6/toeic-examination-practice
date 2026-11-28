import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, LETTERS, type ExamGroup, type ExamItem, type ExamView, type Letter } from '../api'
import Passage, { MarkdownText } from '../components/Passage'
import ReportDialog from '../components/ReportDialog'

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
  const remaining = useRemainingSeconds(exam)

  useEffect(() => {
    api.exam(id).then(setExam).catch((e) => setError(e.message))
  }, [id])

  const items = useMemo(() => exam?.groups.flatMap((g) => g.questions) ?? [], [exam])
  const answered = items.filter((q) => q.choice).length

  if (error) return <p className="error">{error}</p>
  if (!exam) return <p className="muted">Đang tải…</p>

  const submitted = exam.summary.status === 'SUBMITTED'

  const choose = (q: ExamItem, choice: Letter) => {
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

  return (
    <div className="exam-layout">
      <div className="exam-body">
        <h2>{exam.summary.title}</h2>
        {submitted && <ScoreCard exam={exam} />}
        {exam.groups.map((g, i) => {
          const header =
            i === 0 || exam.groups[i - 1].part !== g.part ? <h3 className="part-header">Part {g.part}</h3> : null
          return (
            <div key={g.groupId}>
              {header}
              <GroupBlock group={g} examId={exam.summary.id} submitted={submitted} onChoose={choose} />
            </div>
          )
        })}
      </div>

      <aside className="exam-side">
        {remaining !== null && (
          <div className={`clock ${remaining < 0 ? 'over' : remaining < 300 ? 'warn' : ''}`}>
            {remaining < 0 ? 'Quá giờ ' : ''}
            {formatClock(remaining)}
          </div>
        )}
        <div className="muted">
          Đã làm {answered}/{items.length}
        </div>
        <div className="qgrid">
          {items.map((q) => {
            const cls = submitted ? (q.correct ? 'ok' : q.choice ? 'bad' : 'skip') : q.choice ? 'done' : ''
            return (
              <a
                key={q.questionId}
                href={`#q${q.displayNumber}`}
                className={`${cls} ${q.reported ? 'flagged' : ''}`}
                title={q.reported ? 'Đã báo lỗi' : undefined}
              >
                {q.displayNumber}
              </a>
            )
          })}
        </div>
        {submitted ? (
          <Link to="/" className="button">
            Về trang chủ
          </Link>
        ) : (
          <button className="primary" onClick={submit} disabled={submitting}>
            {submitting ? 'Đang nộp…' : 'Nộp bài'}
          </button>
        )}
      </aside>
    </div>
  )
}

function ScoreCard({ exam }: { exam: ExamView }) {
  const { correctCount, totalCount } = exam.summary
  return (
    <div className="card score">
      <div className="big">
        {correctCount}/{totalCount}
      </div>
      <div>
        {exam.partScores.map((p) => (
          <div key={p.part}>
            Part {p.part}: <strong>{p.correct}</strong>/{p.total}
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
  const questions = group.questions.map((q) => (
    <QuestionBlock
      key={q.questionId}
      q={q}
      examId={examId}
      passage={group.rawPassage}
      submitted={submitted}
      onChoose={onChoose}
    />
  ))
  const source = submitted && group.source && (
    <div className="source">
      Nguồn: {group.source}
      {group.questionFileId && group.pages.length > 0 && (
        <button className="link" onClick={() => setShowPages(!showPages)}>
          {showPages ? 'Ẩn trang gốc' : 'Xem trang gốc'}
        </button>
      )}
      {showPages &&
        group.pages.map((p) => <img key={p} className="page-img" src={api.pageUrl(group.questionFileId!, p)} alt={`Trang ${p}`} />)}
    </div>
  )

  if (!group.passage) {
    return (
      <div className="card group">
        {questions}
        {source}
      </div>
    )
  }
  return (
    <div className="card group split">
      <div className="split-left">
        {group.title && <div className="group-title">{group.title}</div>}
        <Passage text={group.passage} />
      </div>
      <div className="split-right">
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
    <div className="question" id={`q${q.displayNumber}`}>
      <div className="prompt row">
        <span className="grow">
          <strong>{q.displayNumber}.</strong> {q.prompt}
        </span>
        <button
          className={`flag-btn ${reported ? 'on' : ''}`}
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
      <div className="options">
        {LETTERS.map((letter) => {
          let cls = 'option'
          if (q.choice === letter) cls += ' chosen'
          if (submitted && q.answer === letter) cls += ' correct'
          if (submitted && q.choice === letter && q.answer !== letter) cls += ' wrong'
          return (
            <button key={letter} className={cls} disabled={submitted} onClick={() => onChoose(q, letter)}>
              <span className="letter">({letter})</span> {q.options[letter]}
            </button>
          )
        })}
      </div>
      {submitted && (
        <div className="explain">
          {explanation ? (
            <div className="explanation">
              <MarkdownText text={explanation} />
            </div>
          ) : (
            <button className="link" onClick={explain} disabled={loading}>
              {loading ? 'Đang tạo giải thích…' : 'Giải thích (AI)'}
            </button>
          )}
          {error && <span className="error"> {error}</span>}
        </div>
      )}
    </div>
  )
}
