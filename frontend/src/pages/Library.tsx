import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, type BookView, type FileView, type JobView, type TestSpec } from '../api'

/** Tokens used by an import job (input incl. cached / output incl. thinking). */
function tokenUsage(j: JobView) {
  const k = (n: number) => `${Math.round(n / 1000)}k`
  const input = j.inputTokens + j.cacheReadTokens + j.cacheWriteTokens
  return input > 0 ? `${k(input)} vào / ${k(j.outputTokens)} ra` : ''
}

const STATUS_LABEL = { EMPTY: 'Chưa có dữ liệu', DRAFT: 'Chờ duyệt', PUBLISHED: 'Đã publish' }
const JOB_LABEL = { QUEUED: 'Đang chờ', RUNNING: 'Đang chạy', SUCCEEDED: 'Xong', FAILED: 'Lỗi' }

export default function Library() {
  const [books, setBooks] = useState<BookView[]>([])
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.books().then(setBooks).catch((e) => setError(e.message))
  }, [])
  useEffect(load, [load])

  // Poll while an import is running.
  const running = books.some((b) =>
    b.tests.some((t) => t.latestJob && (t.latestJob.status === 'QUEUED' || t.latestJob.status === 'RUNNING')),
  )
  useEffect(() => {
    if (!running) return
    const timer = setInterval(load, 3000)
    return () => clearInterval(timer)
  }, [running, load])

  const retry = async (jobId: number) => {
    try {
      await api.retryJob(jobId)
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const failedCount = books.reduce(
    (n, b) => n + b.tests.filter((t) => t.latestJob?.status === 'FAILED').length,
    0,
  )
  const retryAll = async () => {
    try {
      await api.retryAllFailed()
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  return (
    <div className="stack">
      {error && <p className="error">{error}</p>}
      {failedCount > 0 && (
        <div className="card row">
          <span className="warn-text">{failedCount} đề import lỗi (thường do hết hạn mức Gemini trong ngày).</span>
          <span className="spacer" />
          <button className="primary" onClick={retryAll} disabled={running}>
            Chạy lại tất cả đề lỗi
          </button>
        </div>
      )}
      {books.map((b) => (
        <section className="card" key={b.id}>
          <h2>{b.name}</h2>
          {b.tests.length === 0 ? (
            <p className="muted">Chưa có đề. Dùng form import bên dưới.</p>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Đề</th>
                  <th>Trạng thái</th>
                  <th>Số câu (P5/P6/P7)</th>
                  <th>Cảnh báo</th>
                  <th>Import</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {b.tests.map((t) => (
                  <tr key={t.id}>
                    <td>Test {t.number}</td>
                    <td>
                      <span className={`badge ${t.status.toLowerCase()}`}>{STATUS_LABEL[t.status]}</span>
                    </td>
                    <td>
                      {t.questionCount} ({t.questionsPerPart['5'] ?? 0}/{t.questionsPerPart['6'] ?? 0}/
                      {t.questionsPerPart['7'] ?? 0})
                    </td>
                    <td className={t.warnings.length ? 'warn-text' : 'muted'}>
                      {t.openReports > 0 && (
                        <Link to={`/library/tests/${t.id}`} className="flag-count">
                          ⚑ {t.openReports} báo lỗi
                        </Link>
                      )}{' '}
                      {t.warnings.length ? t.warnings.join('; ') : t.openReports > 0 ? '' : '—'}
                    </td>
                    <td>
                      {t.latestJob && (
                        <>
                          <span className={`badge job-${t.latestJob.status.toLowerCase()}`}>
                            {JOB_LABEL[t.latestJob.status]}
                          </span>{' '}
                          {t.latestJob.status === 'RUNNING' && <span className="muted">{t.latestJob.currentStep}</span>}
                          {t.latestJob.status === 'FAILED' && (
                            <>
                              <span className="error">{t.latestJob.error}</span>{' '}
                              <button className="link" onClick={() => retry(t.latestJob!.id)}>
                                Chạy lại
                              </button>
                            </>
                          )}{' '}
                          <span className="muted">{tokenUsage(t.latestJob)}</span>
                        </>
                      )}
                    </td>
                    <td>{t.status !== 'EMPTY' && <Link to={`/library/tests/${t.id}`}>Duyệt / sửa</Link>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      ))}
      <ImportForm books={books} onDone={load} />
    </div>
  )
}

function ImportForm({ books, onDone }: { books: BookView[]; onDone: () => void }) {
  const [files, setFiles] = useState<FileView[]>([])
  const [bookId, setBookId] = useState<number | ''>('')
  const [newBook, setNewBook] = useState('')
  const [questionFileId, setQuestionFileId] = useState<number | ''>('')
  const [keyFileId, setKeyFileId] = useState<number | ''>('')
  const [rows, setRows] = useState<TestSpec[]>([])
  const [gen, setGen] = useState({ count: 10, firstPage: 1, pagesPerTest: 29 })
  const [preview, setPreview] = useState({ fileId: 0, page: 1 })
  const [uploading, setUploading] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.files().then(setFiles).catch((e) => setError(e.message))
  }, [])

  const upload = async (file: File | undefined, target: 'question' | 'key') => {
    if (!file) return
    setUploading(true)
    setError(null)
    try {
      const f = await api.upload(file)
      setFiles((fs) => [...fs, f])
      if (target === 'question') setQuestionFileId(f.id)
      else setKeyFileId(f.id)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setUploading(false)
    }
  }

  const createBook = async () => {
    try {
      const b = await api.createBook(newBook)
      setNewBook('')
      setBookId(b.id)
      onDone()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const generateRows = () => {
    setRows(
      Array.from({ length: gen.count }, (_, i) => ({
        number: i + 1,
        pageFrom: gen.firstPage + i * gen.pagesPerTest,
        pageTo: gen.firstPage + (i + 1) * gen.pagesPerTest - 1,
        keyFileId: null,
        keyPageFrom: null,
        keyPageTo: null,
      })),
    )
  }

  const setRow = (i: number, patch: Partial<TestSpec>) => setRows(rows.map((r, j) => (i === j ? { ...r, ...patch } : r)))
  const num = (v: string) => (v === '' ? null : Number(v))

  const start = async () => {
    setError(null)
    setMessage(null)
    if (bookId === '' || questionFileId === '') {
      setError('Chọn bộ sách và file đề')
      return
    }
    try {
      const res = await api.startImport({
        bookId,
        questionFileId,
        keyFileId: keyFileId === '' ? null : keyFileId,
        tests: rows,
      })
      setMessage(`Đã xếp hàng ${res.jobIds.length} đề. Tiến độ hiển thị ở bảng phía trên.`)
      onDone()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const pdfs = files.filter((f) => f.pageCount !== null)

  return (
    <section className="card">
      <h2>Import đề từ PDF</h2>
      <p className="muted">
        AI (Gemini) đọc từng đề (Part 5, 6, 7 và bảng đáp án) và lưu thành bản nháp để bạn duyệt trước khi publish. Mỗi
        đề cần 4 lượt gọi; gói miễn phí giới hạn số lượt mỗi phút/ngày nên các đề được xử lý lần lượt.
      </p>
      <div className="form">
        <label>
          Bộ sách
          <select value={bookId} onChange={(e) => setBookId(e.target.value === '' ? '' : Number(e.target.value))}>
            <option value="">— chọn —</option>
            {books.map((b) => (
              <option key={b.id} value={b.id}>
                {b.name}
              </option>
            ))}
          </select>
        </label>
        <div className="row">
          <input placeholder="Hoặc tạo bộ sách mới…" value={newBook} onChange={(e) => setNewBook(e.target.value)} />
          <button onClick={createBook} disabled={!newBook.trim()}>
            Tạo
          </button>
        </div>

        <label>
          File đề (PDF)
          <select
            value={questionFileId}
            onChange={(e) => setQuestionFileId(e.target.value === '' ? '' : Number(e.target.value))}
          >
            <option value="">— chọn file đã upload —</option>
            {pdfs.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name} ({f.pageCount} trang)
              </option>
            ))}
          </select>
          <input type="file" accept=".pdf" disabled={uploading} onChange={(e) => upload(e.target.files?.[0], 'question')} />
        </label>
        <label>
          File đáp án chung (PDF hoặc ảnh; có thể chọn riêng từng đề ở bảng dưới)
          <select value={keyFileId} onChange={(e) => setKeyFileId(e.target.value === '' ? '' : Number(e.target.value))}>
            <option value="">— không —</option>
            {files.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name}
                {f.pageCount ? ` (${f.pageCount} trang)` : ''}
              </option>
            ))}
          </select>
          <input
            type="file"
            accept=".pdf,.png,.jpg,.jpeg,.webp"
            disabled={uploading}
            onChange={(e) => upload(e.target.files?.[0], 'key')}
          />
        </label>
        {uploading && <p className="muted">Đang upload…</p>}

        <fieldset>
          <legend>Xem trang để xác định khoảng trang</legend>
          <div className="row">
            <select value={preview.fileId} onChange={(e) => setPreview({ ...preview, fileId: Number(e.target.value) })}>
              <option value={0}>— file —</option>
              {pdfs.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
            <input
              type="number"
              min={1}
              value={preview.page}
              onChange={(e) => setPreview({ ...preview, page: Number(e.target.value) })}
            />
          </div>
          {preview.fileId > 0 && (
            <img className="page-img small" src={api.pageUrl(preview.fileId, preview.page)} alt="Xem trang" />
          )}
        </fieldset>

        <fieldset>
          <legend>Các đề trong file</legend>
          <div className="row">
            <label className="inline">
              Số đề <input type="number" value={gen.count} onChange={(e) => setGen({ ...gen, count: Number(e.target.value) })} />
            </label>
            <label className="inline">
              Trang đầu
              <input type="number" value={gen.firstPage} onChange={(e) => setGen({ ...gen, firstPage: Number(e.target.value) })} />
            </label>
            <label className="inline">
              Số trang/đề
              <input
                type="number"
                value={gen.pagesPerTest}
                onChange={(e) => setGen({ ...gen, pagesPerTest: Number(e.target.value) })}
              />
            </label>
            <button onClick={generateRows}>Tạo bảng</button>
          </div>
          {rows.length > 0 && (
            <table className="table compact">
              <thead>
                <tr>
                  <th>Test</th>
                  <th>Trang đề</th>
                  <th>File đáp án riêng</th>
                  <th>Trang đáp án</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r, i) => (
                  <tr key={i}>
                    <td>
                      <input type="number" value={r.number} onChange={(e) => setRow(i, { number: Number(e.target.value) })} />
                    </td>
                    <td>
                      <input type="number" value={r.pageFrom} onChange={(e) => setRow(i, { pageFrom: Number(e.target.value) })} />
                      –
                      <input type="number" value={r.pageTo} onChange={(e) => setRow(i, { pageTo: Number(e.target.value) })} />
                    </td>
                    <td>
                      <select value={r.keyFileId ?? ''} onChange={(e) => setRow(i, { keyFileId: num(e.target.value) })}>
                        <option value="">(dùng file chung)</option>
                        {files.map((f) => (
                          <option key={f.id} value={f.id}>
                            {f.name}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <input
                        type="number"
                        value={r.keyPageFrom ?? ''}
                        onChange={(e) => setRow(i, { keyPageFrom: num(e.target.value) })}
                      />
                      –
                      <input
                        type="number"
                        value={r.keyPageTo ?? ''}
                        onChange={(e) => setRow(i, { keyPageTo: num(e.target.value) })}
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </fieldset>
        <button className="primary" onClick={start} disabled={rows.length === 0}>
          Bắt đầu import {rows.length > 0 ? `${rows.length} đề` : ''}
        </button>
        {message && <p className="ok-text">{message}</p>}
        {error && <p className="error">{error}</p>}
      </div>
    </section>
  )
}
