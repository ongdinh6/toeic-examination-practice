import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  api,
  EMPTY_QUESTION,
  GROUP_TYPE_LABEL,
  LETTERS,
  type GroupType,
  type GroupView,
  type QuestionFields,
  type QuestionView,
  type ReportView,
  type TestDetail,
} from '../api'
import NewSectionForm from '../components/NewSectionForm'
import Passage from '../components/Passage'
import QuestionForm from '../components/QuestionForm'

const fieldsOf = (q: QuestionView): QuestionFields => ({
  prompt: q.prompt ?? '',
  optionA: q.optionA ?? '',
  optionB: q.optionB ?? '',
  optionC: q.optionC ?? '',
  optionD: q.optionD ?? '',
  answer: q.answer ?? '',
})

const openReports = (q: QuestionView) => q.reports.filter((r) => r.status === 'OPEN')

/** Side-by-side review: original page images on the left, extracted data (editable) on the right. */
export default function ReviewTest() {
  const id = Number(useParams().id)
  const [test, setTest] = useState<TestDetail | null>(null)
  const [part, setPart] = useState(5)
  const [onlyReported, setOnlyReported] = useState(false)
  const [adding, setAdding] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.test(id).then(setTest).catch((e) => setError(e.message))
  }, [id])
  useEffect(load, [load])

  if (error && !test) return <p className="error">{error}</p>
  if (!test) return <p className="muted">Đang tải…</p>

  const togglePublish = async () => {
    setError(null)
    try {
      await (test.status === 'PUBLISHED' ? api.unpublish(test.id) : api.publish(test.id))
      load()
    } catch (e) {
      setError((e as Error).message)
    }
  }

  const totalOpen = Object.values(test.openReportsPerPart).reduce((a, b) => a + b, 0)
  const groups = test.groups
    .filter((g) => g.part === part)
    .filter((g) => !onlyReported || g.questions.some((q) => openReports(q).length > 0))

  return (
    <div className="stack">
      <section className="card">
        <Link to="/library">← Thư viện</Link>
        <h2>
          {test.bookName} – Test {test.number}{' '}
          <span className={`badge ${test.status.toLowerCase()}`}>{test.status}</span>
        </h2>
        {test.warnings.length > 0 && (
          <ul className="warn-text">
            {test.warnings.map((w) => (
              <li key={w}>{w}</li>
            ))}
          </ul>
        )}
        <div className="row">
          {[5, 6, 7].map((p) => {
            const n = test.openReportsPerPart[String(p)] ?? 0
            return (
              <button key={p} className={p === part ? 'primary' : ''} onClick={() => setPart(p)}>
                Part {p}
                {n > 0 && (
                  <span className="flag-count" title={`${n} báo lỗi chưa xử lý`}>
                    ⚑ {n}
                  </span>
                )}
              </button>
            )
          })}
          {totalOpen > 0 && (
            <label className="inline">
              <input type="checkbox" checked={onlyReported} onChange={(e) => setOnlyReported(e.target.checked)} />
              Chỉ hiện câu bị báo lỗi
            </label>
          )}
          <span className="spacer" />
          <button onClick={() => setAdding(true)}>+ Thêm section</button>
          <button className={test.status === 'PUBLISHED' ? '' : 'primary'} onClick={togglePublish}>
            {test.status === 'PUBLISHED' ? 'Bỏ publish' : 'Publish đề này'}
          </button>
        </div>
        {error && <p className="error">{error}</p>}
      </section>

      {groups.map((g) => (
        <GroupEditor key={g.id} group={g} fileId={test.questionFileId} onChanged={load} />
      ))}
      {groups.length === 0 && <p className="muted">Không có section nào.</p>}

      {adding ? (
        <NewSectionForm
          testId={test.id}
          part={part}
          onCancel={() => setAdding(false)}
          onCreated={() => {
            setAdding(false)
            load()
          }}
        />
      ) : (
        <button className="add-section" onClick={() => setAdding(true)}>
          + Thêm section vào Part {part}
        </button>
      )}
    </div>
  )
}

function GroupEditor({ group, fileId, onChanged }: { group: GroupView; fileId: number; onChanged: () => void }) {
  const [title, setTitle] = useState(group.title ?? '')
  const [passage, setPassage] = useState(group.passage ?? '')
  const [groupType, setGroupType] = useState<GroupType>(group.groupType)
  const [editing, setEditing] = useState(false)
  const [showPages, setShowPages] = useState(false)
  const [addingQuestion, setAddingQuestion] = useState(false)
  const [newQuestion, setNewQuestion] = useState<QuestionFields>({ ...EMPTY_QUESTION })
  const [status, setStatus] = useState<string | null>(null)


  const save = async (nextPassage = passage) => {
    try {
      await api.updateGroup(group.id, { title: title || null, passage: nextPassage || null, groupType })
      setStatus('Đã lưu')
      setEditing(false)
      onChanged()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const remove = async () => {
    if (!confirm('Xóa cả section này cùng các câu hỏi của nó?')) return
    try {
      await api.deleteGroup(group.id)
      onChanged()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const addQuestion = async () => {
    try {
      await api.addQuestion(group.id, newQuestion)
      setNewQuestion({ ...EMPTY_QUESTION })
      setAddingQuestion(false)
      onChanged()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const applyPassage = async (r: ReportView) => {
    setPassage(r.suggestedPassage ?? '')
    await save(r.suggestedPassage ?? '')
  }

  const numbers = group.questions.map((q) => q.number)
  const flagged = group.questions.some((q) => openReports(q).length > 0)
  return (
    <section className={`card review-group ${flagged ? 'flagged' : ''}`}>
      <div className="row">
        <strong>
          Câu {Math.min(...numbers)}
          {numbers.length > 1 ? `–${Math.max(...numbers)}` : ''}
        </strong>
        <span className="badge">{GROUP_TYPE_LABEL[group.groupType]}</span>
        {flagged && <span className="flag-count">⚑ có báo lỗi</span>}
        <span className="muted">{group.pages.length ? `Trang ${group.pages.join(', ')}` : 'Tự tạo'}</span>
        <span className="spacer" />
        {group.pages.length > 0 && (
          <button className="link" onClick={() => setShowPages(!showPages)}>
            {showPages ? 'Ẩn trang gốc' : 'Xem trang gốc'}
          </button>
        )}
        {group.part !== 5 && (
          <button className="link" onClick={() => setEditing(!editing)}>
            {editing ? 'Hủy' : 'Sửa đoạn văn'}
          </button>
        )}
        <button className="link danger" onClick={remove}>
          Xóa section
        </button>
      </div>
      <div className={showPages ? 'split' : ''}>
        {showPages && (
          <div className="split-left">
            {group.pages.map((p) => (
              <img key={p} className="page-img" src={api.pageUrl(fileId, p)} alt={`Trang ${p}`} />
            ))}
          </div>
        )}
        <div className={showPages ? 'split-right' : ''}>
          {group.part !== 5 &&
            (editing ? (
              <div className="form">
                <label>
                  Loại
                  <select value={groupType} onChange={(e) => setGroupType(e.target.value as GroupType)}>
                    {(['PASSAGE', 'DOUBLE', 'TRIPLE'] as GroupType[]).map((t) => (
                      <option key={t} value={t}>
                        {GROUP_TYPE_LABEL[t]}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Tiêu đề
                  <input value={title} onChange={(e) => setTitle(e.target.value)} />
                </label>
                <label>
                  Đoạn văn (Markdown; chỗ trống Part 6 ghi [[131]]; nhiều văn bản ngăn bằng dòng ---)
                  <textarea rows={16} value={passage} onChange={(e) => setPassage(e.target.value)} />
                </label>
                <button className="primary" onClick={() => save()}>
                  Lưu đoạn văn
                </button>
              </div>
            ) : (
              <>
                {group.title && <div className="group-title">{group.title}</div>}
                {group.passage && <Passage text={group.passage} />}
              </>
            ))}
          {status && <p className="muted">{status}</p>}
          {group.questions.map((q) => (
            <QuestionEditor key={q.id} q={q} onChanged={onChanged} onApplyPassage={applyPassage} />
          ))}
          {group.groupType !== 'SINGLE' &&
            (addingQuestion ? (
              <div className="question">
                <strong>Câu mới</strong>
                <QuestionForm value={newQuestion} onChange={setNewQuestion} name={`add-${group.id}`} />
                <div className="row">
                  <button className="primary small" onClick={addQuestion}>
                    Lưu câu
                  </button>
                  <button className="small" onClick={() => setAddingQuestion(false)}>
                    Hủy
                  </button>
                </div>
              </div>
            ) : (
              <button className="link" onClick={() => setAddingQuestion(true)}>
                + Thêm câu vào section này
              </button>
            ))}
        </div>
      </div>
    </section>
  )
}

function QuestionEditor({
  q,
  onChanged,
  onApplyPassage,
}: {
  q: QuestionView
  onChanged: () => void
  onApplyPassage: (r: ReportView) => Promise<void>
}) {
  const [draft, setDraft] = useState(() => fieldsOf(q))
  const [saved, setSaved] = useState(() => fieldsOf(q))
  const [status, setStatus] = useState<string | null>(null)
  const [showResolved, setShowResolved] = useState(false)
  const dirty = JSON.stringify(draft) !== JSON.stringify(saved)
  const open = openReports(q)
  const resolved = q.reports.filter((r) => r.status === 'RESOLVED')

  const save = async () => {
    try {
      await api.updateQuestion(q.id, { ...draft, answer: draft.answer || null })
      setSaved(draft)
      setStatus('Đã lưu')
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  const remove = async () => {
    if (!confirm(`Xóa câu ${q.number}?`)) return
    try {
      await api.deleteQuestion(q.id)
      onChanged()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  /** Copies the suggested values into the form; the user still reviews and saves. */
  const applySuggestion = (r: ReportView) => {
    setDraft({
      prompt: r.suggestedPrompt ?? draft.prompt,
      optionA: r.suggestedOptionA ?? draft.optionA,
      optionB: r.suggestedOptionB ?? draft.optionB,
      optionC: r.suggestedOptionC ?? draft.optionC,
      optionD: r.suggestedOptionD ?? draft.optionD,
      answer: r.suggestedAnswer ?? draft.answer,
    })
    setStatus('Đã điền bản sửa đề xuất vào form — kiểm tra rồi bấm Lưu.')
  }

  const setReportStatus = async (r: ReportView, resolve: boolean) => {
    try {
      if (resolve && dirty) await save()
      await (resolve ? api.resolveReport(r.id) : api.reopenReport(r.id))
      onChanged()
    } catch (e) {
      setStatus((e as Error).message)
    }
  }

  return (
    <div className={`question ${draft.answer ? '' : 'missing'} ${open.length ? 'reported' : ''}`}>
      <div className="row">
        <strong>Câu {q.number}</strong>
        {open.length > 0 && <span className="flag-count">⚑ {open.length} báo lỗi</span>}
        <span className="spacer" />
        <button className="link danger" onClick={remove}>
          Xóa câu
        </button>
      </div>
      <QuestionForm value={draft} onChange={setDraft} name={`ans-${q.id}`} />
      {!draft.answer && <div className="warn-text">Chưa có đáp án</div>}
      {dirty && (
        <button className="primary small" onClick={save}>
          Lưu câu {q.number}
        </button>
      )}
      {status && <span className="muted"> {status}</span>}

      {open.map((r) => (
        <ReportCard
          key={r.id}
          r={r}
          q={saved}
          onApply={() => applySuggestion(r)}
          onApplyPassage={() => onApplyPassage(r)}
          onResolve={() => setReportStatus(r, true)}
        />
      ))}
      {resolved.length > 0 && (
        <div className="small-text">
          <button className="link" onClick={() => setShowResolved(!showResolved)}>
            {showResolved ? 'Ẩn' : 'Xem'} {resolved.length} báo lỗi đã xử lý
          </button>
          {showResolved &&
            resolved.map((r) => (
              <div key={r.id} className="report resolved">
                <span>{r.reason}</span>{' '}
                <button className="link" onClick={() => setReportStatus(r, false)}>
                  Mở lại
                </button>
              </div>
            ))}
        </div>
      )}
    </div>
  )
}

/** One open report: the reason, what the learner wants changed, and the actions. */
function ReportCard({
  r,
  q,
  onApply,
  onApplyPassage,
  onResolve,
}: {
  r: ReportView
  q: QuestionFields
  onApply: () => void
  onApplyPassage: () => void
  onResolve: () => void
}) {
  const suggested: [string, string | null, string][] = [
    ['Đề bài', r.suggestedPrompt, q.prompt],
    ...LETTERS.map((l) => [`(${l})`, r[`suggestedOption${l}` as 'suggestedOptionA'], q[`option${l}` as 'optionA']] as [string, string | null, string]),
    ['Đáp án', r.suggestedAnswer, q.answer],
  ]
  const changes = suggested.filter(([, s, cur]) => s !== null && s !== cur)
  return (
    <div className="report">
      <div>
        <strong>⚑ Lý do:</strong> {r.reason}
        <span className="muted small-text"> · {new Date(r.createdAt).toLocaleString('vi-VN')}</span>
      </div>
      {changes.length > 0 ? (
        <ul className="changes">
          {changes.map(([label, s, cur]) => (
            <li key={label}>
              {label}: <del>{cur || '(trống)'}</del> → <ins>{s}</ins>
            </li>
          ))}
        </ul>
      ) : (
        <div className="muted small-text">Không đề xuất thay đổi nội dung câu hỏi.</div>
      )}
      {r.suggestedPassage && <div className="muted small-text">Có đề xuất sửa đoạn văn.</div>}
      <div className="row">
        {changes.length > 0 && (
          <button className="small" onClick={onApply}>
            Áp dụng đề xuất
          </button>
        )}
        {r.suggestedPassage && (
          <button className="small" onClick={onApplyPassage}>
            Áp dụng đoạn văn đề xuất
          </button>
        )}
        <button className="small primary" onClick={onResolve}>
          Đánh dấu đã xử lý
        </button>
      </div>
    </div>
  )
}
