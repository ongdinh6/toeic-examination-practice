import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, type Mistakes } from '../api'

/** Reminds the learner of questions they last answered wrong and starts an exam made of those. Hidden when none. */
export default function MistakesReminder() {
  const navigate = useNavigate()
  const [mistakes, setMistakes] = useState<Mistakes | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    // Only a reminder: the page works without it, so a failure just leaves it out.
    api.mistakes().then(setMistakes).catch(() => setMistakes(null))
  }, [])

  if (!mistakes || mistakes.total === 0) return null

  const start = async () => {
    setBusy(true)
    setError(null)
    try {
      const exam = await api.createExam({ mode: 'MISTAKES', bookIds: [] })
      navigate(`/exams/${exam.id}`)
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <section className="flex flex-col gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-4 sm:flex-row sm:items-center sm:px-6 dark:border-amber-900 dark:bg-amber-950/50">
      <div className="min-w-0 text-sm text-amber-900 dark:text-amber-200">
        <p className="text-base font-semibold">Bạn có {mistakes.total} câu sai cần làm lại</p>
        <p className="mt-0.5">
          {Object.entries(mistakes.perPart)
            .map(([part, n]) => `Part ${part}: ${n} câu`)
            .join(' · ')}
          . Làm đúng một lần là câu đó được gỡ khỏi danh sách.
        </p>
        {error && <p className="error-text mt-1">{error}</p>}
      </div>
      <button className="btn btn-primary shrink-0 sm:ml-auto" onClick={start} disabled={busy}>
        {busy ? 'Đang tạo…' : 'Làm lại câu sai'}
      </button>
    </section>
  )
}
