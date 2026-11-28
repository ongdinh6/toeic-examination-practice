import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, type BookView, type ExamMode, type ExamSummary } from '../api'

const PART_DEFAULT_COUNT: Record<number, number> = { 5: 30, 6: 16, 7: 20 }

export default function Home() {
  const navigate = useNavigate()
  const [books, setBooks] = useState<BookView[]>([])
  const [exams, setExams] = useState<ExamSummary[]>([])
  const [mode, setMode] = useState<ExamMode>('FULL_READING')
  const [part, setPart] = useState(5)
  const [count, setCount] = useState(30)
  const [bookIds, setBookIds] = useState<number[]>([])
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const load = () => {
    api.books().then(setBooks).catch((e) => setError(e.message))
    api.exams().then(setExams).catch((e) => setError(e.message))
  }
  useEffect(load, [])

  const usable = books.filter((b) => b.tests.some((t) => t.status === 'PUBLISHED'))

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
    load()
  }

  return (
    <div className="stack">
      <section className="card">
        <h2>Tạo đề mới</h2>
        <p className="muted">
          Câu hỏi được bốc ngẫu nhiên từ các đề đã publish, trộn giữa các bộ đề. Câu bạn chưa làm được ưu tiên.
        </p>
        {usable.length === 0 ? (
          <p>
            Chưa có đề nào được publish. Vào <Link to="/library">Thư viện đề</Link> để import và duyệt đề.
          </p>
        ) : (
          <div className="form">
            <label>
              Chế độ
              <select value={mode} onChange={(e) => setMode(e.target.value as ExamMode)}>
                <option value="FULL_READING">Full Reading (Part 5–7, 100 câu, 75 phút)</option>
                <option value="PART">Luyện theo Part</option>
              </select>
            </label>
            {mode === 'PART' && (
              <>
                <label>
                  Part
                  <select
                    value={part}
                    onChange={(e) => {
                      const p = Number(e.target.value)
                      setPart(p)
                      setCount(PART_DEFAULT_COUNT[p])
                    }}
                  >
                    <option value={5}>Part 5 – Điền câu</option>
                    <option value={6}>Part 6 – Điền đoạn văn</option>
                    <option value={7}>Part 7 – Đọc hiểu</option>
                  </select>
                </label>
                <label>
                  Số câu (tối thiểu)
                  <input type="number" min={1} max={200} value={count} onChange={(e) => setCount(Number(e.target.value))} />
                </label>
              </>
            )}
            <fieldset>
              <legend>Bộ sách (để trống = tất cả)</legend>
              {usable.map((b) => (
                <label key={b.id} className="inline">
                  <input
                    type="checkbox"
                    checked={bookIds.includes(b.id)}
                    onChange={(e) =>
                      setBookIds(e.target.checked ? [...bookIds, b.id] : bookIds.filter((id) => id !== b.id))
                    }
                  />
                  {b.name} ({b.tests.filter((t) => t.status === 'PUBLISHED').length} đề)
                </label>
              ))}
            </fieldset>
            <button className="primary" onClick={create} disabled={busy}>
              {busy ? 'Đang tạo…' : 'Bắt đầu làm bài'}
            </button>
          </div>
        )}
        {error && <p className="error">{error}</p>}
      </section>

      <section className="card">
        <h2>Lịch sử làm bài</h2>
        {exams.length === 0 ? (
          <p className="muted">Chưa có bài nào.</p>
        ) : (
          <table className="table">
            <thead>
              <tr>
                <th>Đề</th>
                <th>Ngày tạo</th>
                <th>Kết quả</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {exams.map((e) => (
                <tr key={e.id}>
                  <td>
                    <Link to={`/exams/${e.id}`}>{e.title}</Link>
                  </td>
                  <td>{new Date(e.createdAt).toLocaleString('vi-VN')}</td>
                  <td>
                    {e.status === 'SUBMITTED' ? (
                      <strong>
                        {e.correctCount}/{e.totalCount}
                      </strong>
                    ) : (
                      <span className="badge">Đang làm</span>
                    )}
                  </td>
                  <td>
                    <button className="link danger" onClick={() => remove(e.id)}>
                      Xóa
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  )
}
