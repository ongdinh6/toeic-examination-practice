import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, type BookView, type FileView, type JobView, type TestSpec, type TestStatus } from '../api'
import { cn } from '../cn'
import ExplanationPanel from '../components/ExplanationPanel'

/** Tokens used by an import job (input incl. cached / output incl. thinking). */
function tokenUsage(j: JobView) {
  const k = (n: number) => `${Math.round(n / 1000)}k`
  const input = j.inputTokens + j.cacheReadTokens + j.cacheWriteTokens
  return input > 0 ? `${k(input)} vào / ${k(j.outputTokens)} ra` : ''
}

const STATUS: Record<TestStatus, [string, string]> = {
  EMPTY: ['Chưa có dữ liệu', ''],
  DRAFT: ['Chờ duyệt', 'badge-amber'],
  PUBLISHED: ['Đã publish', 'badge-green'],
}
const JOB: Record<JobView['status'], [string, string]> = {
  QUEUED: ['Đang chờ', ''],
  RUNNING: ['Đang chạy', 'badge-indigo'],
  SUCCEEDED: ['Xong', 'badge-green'],
  FAILED: ['Lỗi', 'badge-red'],
}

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

  const failedCount = books.reduce((n, b) => n + b.tests.filter((t) => t.latestJob?.status === 'FAILED').length, 0)
  const retryAll = async () => {
    try {
      await api.retryAllFailed()
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end gap-3">
        <div>
          <h1 className="text-2xl">Thư viện đề</h1>
          <p className="muted text-sm">Import, duyệt và publish đề vào ngân hàng câu hỏi.</p>
        </div>
        {running && <span className="badge badge-indigo ml-auto animate-pulse">Đang import…</span>}
      </div>

      {error && <p className="error-text">{error}</p>}
      {failedCount > 0 && (
        <div className="flex flex-col gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-4 sm:flex-row sm:items-center dark:border-amber-900 dark:bg-amber-950/50">
          <p className="text-sm text-amber-900 dark:text-amber-200">
            <strong>{failedCount} đề</strong> import lỗi (thường do hết hạn mức Gemini trong ngày).
          </p>
          <button className="btn btn-primary sm:ml-auto" onClick={retryAll} disabled={running}>
            Chạy lại tất cả đề lỗi
          </button>
        </div>
      )}

      <ExplanationPanel books={books} onProgress={load} />

      {books.map((b) => (
        <section className="card" key={b.id}>
          <h2 className="mb-4 text-lg">{b.name}</h2>
          {b.tests.length === 0 ? (
            <p className="muted text-sm">Chưa có đề. Dùng form import bên dưới.</p>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Đề</th>
                    <th>Trạng thái</th>
                    <th>Số câu (P5/P6/P7)</th>
                    <th>Giải thích</th>
                    <th>Cảnh báo</th>
                    <th>Import</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {b.tests.map((t) => (
                    <tr key={t.id}>
                      <td className="font-medium whitespace-nowrap">Test {t.number}</td>
                      <td>
                        <span className={cn('badge', STATUS[t.status][1])}>{STATUS[t.status][0]}</span>
                      </td>
                      <td className="whitespace-nowrap tabular-nums">
                        {t.questionCount}{' '}
                        <span className="muted">
                          ({t.questionsPerPart['5'] ?? 0}/{t.questionsPerPart['6'] ?? 0}/{t.questionsPerPart['7'] ?? 0})
                        </span>
                      </td>
                      <td className="whitespace-nowrap tabular-nums">
                        {t.questionCount > 0 ? (
                          `${t.questionCount - t.missingExplanations}/${t.questionCount}`
                        ) : (
                          <span className="muted">—</span>
                        )}
                      </td>
                      <td className="max-w-xs">
                        <div className="flex flex-wrap items-center gap-1.5">
                          {t.openReports > 0 && (
                            <Link to={`/library/tests/${t.id}`} className="flag-pill">
                              ⚑ {t.openReports} báo lỗi
                            </Link>
                          )}
                          {t.warnings.length > 0 ? (
                            <span className="text-xs text-amber-700 dark:text-amber-400">{t.warnings.join('; ')}</span>
                          ) : (
                            t.openReports === 0 && <span className="muted">—</span>
                          )}
                        </div>
                      </td>
                      <td className="max-w-sm">
                        {t.latestJob && (
                          <div className="space-y-1 text-xs">
                            <span className={cn('badge', JOB[t.latestJob.status][1])}>{JOB[t.latestJob.status][0]}</span>
                            {t.latestJob.status === 'RUNNING' && <div className="muted">{t.latestJob.currentStep}</div>}
                            {t.latestJob.status === 'FAILED' && (
                              <div>
                                <span className="text-rose-600 dark:text-rose-400">{t.latestJob.error}</span>{' '}
                                <button className="btn-link text-xs" onClick={() => retry(t.latestJob!.id)}>
                                  Chạy lại
                                </button>
                              </div>
                            )}
                            <div className="muted">{tokenUsage(t.latestJob)}</div>
                          </div>
                        )}
                      </td>
                      <td className="text-right whitespace-nowrap">
                        {t.status !== 'EMPTY' && (
                          <Link to={`/library/tests/${t.id}`} className="btn btn-sm">
                            Duyệt / sửa
                          </Link>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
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
  const fileInput =
    'block w-full text-sm text-slate-500 file:mr-3 file:cursor-pointer file:rounded-lg file:border-0 file:bg-indigo-50 file:px-3 file:py-2 file:text-sm file:font-medium file:text-indigo-700 hover:file:bg-indigo-100 dark:file:bg-indigo-950 dark:file:text-indigo-300'

  return (
    <section className="card">
      <h2 className="text-lg">Import đề từ PDF</h2>
      <p className="muted mt-1 text-sm">
        AI (Gemini) đọc từng đề (Part 5, 6, 7 và bảng đáp án) và lưu thành bản nháp để bạn duyệt trước khi publish. Mỗi
        đề cần 4 lượt gọi; gói miễn phí giới hạn số lượt mỗi phút/ngày nên các đề được xử lý lần lượt.
      </p>

      <div className="mt-6 grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="space-y-4">
          <label className="label">
            Bộ sách
            <select
              className="field"
              value={bookId}
              onChange={(e) => setBookId(e.target.value === '' ? '' : Number(e.target.value))}
            >
              <option value="">— chọn —</option>
              {books.map((b) => (
                <option key={b.id} value={b.id}>
                  {b.name}
                </option>
              ))}
            </select>
          </label>
          <div className="flex gap-2">
            <input
              className="field"
              placeholder="Hoặc tạo bộ sách mới…"
              value={newBook}
              onChange={(e) => setNewBook(e.target.value)}
            />
            <button className="btn" onClick={createBook} disabled={!newBook.trim()}>
              Tạo
            </button>
          </div>

          <label className="label">
            File đề (PDF)
            <select
              className="field"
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
            <input
              type="file"
              accept=".pdf"
              className={fileInput}
              disabled={uploading}
              onChange={(e) => upload(e.target.files?.[0], 'question')}
            />
          </label>
          <label className="label">
            <span>
              File đáp án chung{' '}
              <span className="muted font-normal">(PDF hoặc ảnh; có thể chọn riêng từng đề ở bảng dưới)</span>
            </span>
            <select
              className="field"
              value={keyFileId}
              onChange={(e) => setKeyFileId(e.target.value === '' ? '' : Number(e.target.value))}
            >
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
              className={fileInput}
              disabled={uploading}
              onChange={(e) => upload(e.target.files?.[0], 'key')}
            />
          </label>
          {uploading && <p className="muted animate-pulse text-sm">Đang upload…</p>}
        </div>

        <div className="rounded-xl bg-slate-50 p-4 dark:bg-slate-800/50">
          <div className="mb-3 text-sm font-medium">Xem trang để xác định khoảng trang</div>
          <div className="flex gap-2">
            <select
              className="field"
              value={preview.fileId}
              onChange={(e) => setPreview({ ...preview, fileId: Number(e.target.value) })}
            >
              <option value={0}>— file —</option>
              {pdfs.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
            <input
              className="field w-24"
              type="number"
              min={1}
              value={preview.page}
              onChange={(e) => setPreview({ ...preview, page: Number(e.target.value) })}
            />
          </div>
          {preview.fileId > 0 && (
            <img
              className="page-img mx-auto max-w-sm"
              src={api.pageUrl(preview.fileId, preview.page)}
              alt="Xem trang"
            />
          )}
        </div>
      </div>

      <div className="mt-6 border-t border-slate-200 pt-6 dark:border-slate-800">
        <div className="mb-3 text-sm font-medium">Các đề trong file</div>
        <div className="flex flex-wrap items-end gap-3">
          <label className="label">
            Số đề
            <input
              className="field w-24"
              type="number"
              value={gen.count}
              onChange={(e) => setGen({ ...gen, count: Number(e.target.value) })}
            />
          </label>
          <label className="label">
            Trang đầu
            <input
              className="field w-24"
              type="number"
              value={gen.firstPage}
              onChange={(e) => setGen({ ...gen, firstPage: Number(e.target.value) })}
            />
          </label>
          <label className="label">
            Số trang/đề
            <input
              className="field w-24"
              type="number"
              value={gen.pagesPerTest}
              onChange={(e) => setGen({ ...gen, pagesPerTest: Number(e.target.value) })}
            />
          </label>
          <button className="btn" onClick={generateRows}>
            Tạo bảng
          </button>
        </div>
        {rows.length > 0 && (
          <div className="table-wrap mt-4">
            <table className="table">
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
                      <input
                        className="field field-sm"
                        type="number"
                        value={r.number}
                        onChange={(e) => setRow(i, { number: Number(e.target.value) })}
                      />
                    </td>
                    <td className="whitespace-nowrap">
                      <input
                        className="field field-sm"
                        type="number"
                        value={r.pageFrom}
                        onChange={(e) => setRow(i, { pageFrom: Number(e.target.value) })}
                      />{' '}
                      –{' '}
                      <input
                        className="field field-sm"
                        type="number"
                        value={r.pageTo}
                        onChange={(e) => setRow(i, { pageTo: Number(e.target.value) })}
                      />
                    </td>
                    <td>
                      <select
                        className="field py-1"
                        value={r.keyFileId ?? ''}
                        onChange={(e) => setRow(i, { keyFileId: num(e.target.value) })}
                      >
                        <option value="">(dùng file chung)</option>
                        {files.map((f) => (
                          <option key={f.id} value={f.id}>
                            {f.name}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="whitespace-nowrap">
                      <input
                        className="field field-sm"
                        type="number"
                        value={r.keyPageFrom ?? ''}
                        onChange={(e) => setRow(i, { keyPageFrom: num(e.target.value) })}
                      />{' '}
                      –{' '}
                      <input
                        className="field field-sm"
                        type="number"
                        value={r.keyPageTo ?? ''}
                        onChange={(e) => setRow(i, { keyPageTo: num(e.target.value) })}
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="mt-5 flex flex-wrap items-center gap-3">
          <button className="btn btn-primary" onClick={start} disabled={rows.length === 0}>
            Bắt đầu import {rows.length > 0 ? `${rows.length} đề` : ''}
          </button>
          {message && <p className="text-sm text-emerald-700 dark:text-emerald-400">{message}</p>}
          {error && <p className="error-text">{error}</p>}
        </div>
      </div>
    </section>
  )
}
