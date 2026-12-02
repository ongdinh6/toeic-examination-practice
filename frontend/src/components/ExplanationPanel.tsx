import { useEffect, useState } from 'react'
import { api, type BookView, type ExplanationStatus } from '../api'

/** Library banner: how many published questions still lack a stored explanation, and the button that writes them. */
export default function ExplanationPanel({ books, onProgress }: { books: BookView[]; onProgress: () => void }) {
  const [status, setStatus] = useState<ExplanationStatus | null>(null)
  const [error, setError] = useState<string | null>(null)
  const running = status?.running ?? false

  useEffect(() => {
    api.explanationStatus().then(setStatus).catch((e) => setError(e.message))
  }, [])

  useEffect(() => {
    if (!running) return
    const timer = setInterval(() => {
      api.explanationStatus().then(setStatus).catch((e) => setError(e.message))
      onProgress()
    }, 5000)
    return () => clearInterval(timer)
  }, [running, onProgress])

  const start = async () => {
    setError(null)
    try {
      setStatus(await api.generateExplanations())
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const missing = books
    .flatMap((b) => b.tests)
    .filter((t) => t.status === 'PUBLISHED')
    .reduce((n, t) => n + t.missingExplanations, 0)
  const problem = error ?? status?.error
  if (missing === 0 && !running && !problem) return null

  return (
    <section className="card flex flex-col gap-3 sm:flex-row sm:items-center">
      <div className="min-w-0 text-sm">
        <p>
          <strong>{missing} câu</strong> trong các đề đã publish chưa có giải thích.
        </p>
        {running ? (
          <p className="muted">
            {status?.current ? `Đang viết: ${status.current}` : 'Đang chờ đến lượt…'}
            {status && status.waiting > 0 && ` · còn ${status.waiting} đề chờ`}
          </p>
        ) : (
          <p className="muted">AI viết cho cả đề rồi lưu lại; học viên đọc ngay khi xem kết quả.</p>
        )}
        {problem && <p className="error-text">{problem}</p>}
      </div>
      <button className="btn btn-primary shrink-0 sm:ml-auto" onClick={start} disabled={running || missing === 0}>
        {running ? 'Đang tạo…' : 'Tạo giải thích'}
      </button>
    </section>
  )
}
