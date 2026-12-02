import { useCallback, useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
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
import { cn } from '../cn'
import ExplanationEditor from '../components/ExplanationEditor'
import NewSectionForm from '../components/NewSectionForm'
import Passage from '../components/Passage'
import QuestionForm from '../components/QuestionForm'
import { useCrumb } from '../crumbs'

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
  useCrumb(test && `${test.bookName} – Test ${test.number}`)
  const [part, setPart] = useState(5)
  const [onlyReported, setOnlyReported] = useState(false)
  const [adding, setAdding] = useState(false)
  /** Bumped on every "add section" click so the form scrolls into view and takes focus, even if already open. */
  const [addRequest, setAddRequest] = useState(0)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    api.test(id).then(setTest).catch((e) => setError(e.message))
  }, [id])
  useEffect(load, [load])

  if (error && !test) return <p className="error-text">{error}</p>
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

  const startAdding = () => {
    setAdding(true)
    setAddRequest((n) => n + 1)
  }

  const totalOpen = Object.values(test.openReportsPerPart).reduce((a, b) => a + b, 0)
  const groups = test.groups
    .filter((g) => g.part === part)
    .filter((g) => !onlyReported || g.questions.some((q) => openReports(q).length > 0))

  return (
    <div className="space-y-5">
      <section className="card space-y-4">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-xl sm:text-2xl">
            {test.bookName} – Test {test.number}
          </h1>
          <span className={cn('badge', test.status === 'PUBLISHED' ? 'badge-green' : 'badge-amber')}>
            {test.status === 'PUBLISHED' ? 'Đã publish' : 'Chờ duyệt'}
          </span>
          {totalOpen > 0 && <span className="flag-pill">⚑ {totalOpen} báo lỗi</span>}
        </div>
        {test.warnings.length > 0 && (
          <ul className="list-disc space-y-0.5 rounded-xl bg-amber-50 py-3 pr-3 pl-8 text-sm text-amber-900 dark:bg-amber-950/50 dark:text-amber-200">
            {test.warnings.map((w) => (
              <li key={w}>{w}</li>
            ))}
          </ul>
        )}
        <div className="flex flex-wrap items-center gap-3">
          <div className="inline-flex rounded-xl bg-slate-100 p-1 dark:bg-slate-800">
            {[5, 6, 7].map((p) => {
              const n = test.openReportsPerPart[String(p)] ?? 0
              return (
                <button
                  key={p}
                  onClick={() => setPart(p)}
                  className={cn(
                    'flex cursor-pointer items-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-medium transition sm:px-4',
                    p === part
                      ? 'bg-white text-slate-900 shadow-sm dark:bg-slate-950 dark:text-white'
                      : 'text-slate-600 hover:text-slate-900 dark:text-slate-400',
                  )}
                >
                  Part {p}
                  {n > 0 && (
                    <span className="flag-pill" title={`${n} báo lỗi chưa xử lý`}>
                      ⚑ {n}
                    </span>
                  )}
                </button>
              )
            })}
          </div>
          {totalOpen > 0 && (
            <label className="flex items-center gap-2 text-sm">
              <input
                type="checkbox"
                className="size-4 accent-rose-600"
                checked={onlyReported}
                onChange={(e) => setOnlyReported(e.target.checked)}
              />
              Chỉ hiện câu bị báo lỗi
            </label>
          )}
          <div className="flex w-full gap-2 sm:ml-auto sm:w-auto">
            <button className="btn flex-1 sm:flex-none" onClick={startAdding}>
              + Thêm section
            </button>
            <button
              className={cn('btn flex-1 sm:flex-none', test.status !== 'PUBLISHED' && 'btn-primary')}
              onClick={togglePublish}
            >
              {test.status === 'PUBLISHED' ? 'Bỏ publish' : 'Publish đề này'}
            </button>
          </div>
        </div>
        {error && <p className="error-text">{error}</p>}
      </section>

      {groups.map((g) => (
        <GroupEditor key={g.id} group={g} fileId={test.questionFileId} onChanged={load} />
      ))}
      {groups.length === 0 && <p className="muted text-center text-sm">Không có section nào.</p>}

      {adding ? (
        <NewSectionForm
          key={part}
          testId={test.id}
          part={part}
          focusKey={addRequest}
          onCancel={() => setAdding(false)}
          onCreated={() => {
            setAdding(false)
            load()
          }}
        />
      ) : (
        <button
          className="w-full cursor-pointer rounded-2xl border-2 border-dashed border-slate-300 py-5 text-sm font-medium text-slate-500 transition hover:border-indigo-400 hover:text-indigo-600 dark:border-slate-700"
          onClick={startAdding}
        >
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
    <section className={cn('card', flagged && 'border-2 !border-rose-400 dark:!border-rose-700')}>
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <strong className="text-base">
          Câu {Math.min(...numbers)}
          {numbers.length > 1 ? `–${Math.max(...numbers)}` : ''}
        </strong>
        <span className="badge">{GROUP_TYPE_LABEL[group.groupType]}</span>
        {flagged && <span className="flag-pill">⚑ có báo lỗi</span>}
        <span className="muted text-xs">{group.pages.length ? `Trang ${group.pages.join(', ')}` : 'Tự tạo'}</span>
        <div className="flex w-full flex-wrap gap-x-4 gap-y-1 sm:ml-auto sm:w-auto">
          {group.pages.length > 0 && (
            <button className="btn-link" onClick={() => setShowPages(!showPages)}>
              {showPages ? 'Ẩn trang gốc' : 'Xem trang gốc'}
            </button>
          )}
          {group.part !== 5 && (
            <button className="btn-link" onClick={() => setEditing(!editing)}>
              {editing ? 'Hủy sửa' : 'Sửa đoạn văn'}
            </button>
          )}
          <button className="btn-link-danger" onClick={remove}>
            Xóa section
          </button>
        </div>
      </div>
      <div className={cn(showPages && 'grid grid-cols-1 gap-6 lg:grid-cols-2')}>
        {showPages && (
          <div className="min-w-0 lg:max-h-[80vh] lg:overflow-y-auto">
            {group.pages.map((p) => (
              <img key={p} className="page-img first:mt-0" src={api.pageUrl(fileId, p)} alt={`Trang ${p}`} />
            ))}
          </div>
        )}
        <div className="min-w-0 space-y-4">
          {group.part !== 5 &&
            (editing ? (
              <div className="space-y-3 rounded-xl bg-slate-50 p-4 dark:bg-slate-800/50">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-[180px_1fr]">
                  <label className="label">
                    Loại
                    <select
                      className="field"
                      value={groupType}
                      onChange={(e) => setGroupType(e.target.value as GroupType)}
                    >
                      {(['PASSAGE', 'DOUBLE', 'TRIPLE'] as GroupType[]).map((t) => (
                        <option key={t} value={t}>
                          {GROUP_TYPE_LABEL[t]}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="label">
                    Tiêu đề
                    <input className="field" value={title} onChange={(e) => setTitle(e.target.value)} />
                  </label>
                </div>
                <label className="label">
                  <span>
                    Đoạn văn{' '}
                    <span className="muted font-normal">
                      (Markdown; chỗ trống Part 6 ghi [[131]]; nhiều văn bản ngăn bằng dòng ---)
                    </span>
                  </span>
                  <textarea
                    className="field font-mono text-xs"
                    rows={16}
                    autoFocus
                    value={passage}
                    onChange={(e) => setPassage(e.target.value)}
                  />
                </label>
                <button className="btn btn-primary" onClick={() => save()}>
                  Lưu đoạn văn
                </button>
              </div>
            ) : (
              <div className="rounded-xl bg-slate-50/70 p-4 dark:bg-slate-800/30">
                {group.title && <p className="muted mb-2 text-sm italic">{group.title}</p>}
                {group.passage && <Passage text={group.passage} />}
              </div>
            ))}
          {status && <p className="muted text-sm">{status}</p>}
          {group.questions.map((q) => (
            <QuestionEditor key={q.id} q={q} onChanged={onChanged} onApplyPassage={applyPassage} />
          ))}
          {group.groupType !== 'SINGLE' &&
            (addingQuestion ? (
              <div className="space-y-3 rounded-xl border-2 border-indigo-400 p-4">
                <strong className="text-sm">Câu mới</strong>
                <QuestionForm value={newQuestion} onChange={setNewQuestion} name={`add-${group.id}`} autoFocus />
                <div className="flex gap-2">
                  <button className="btn btn-primary btn-sm" onClick={addQuestion}>
                    Lưu câu
                  </button>
                  <button className="btn btn-sm" onClick={() => setAddingQuestion(false)}>
                    Hủy
                  </button>
                </div>
              </div>
            ) : (
              <button className="btn-link" onClick={() => setAddingQuestion(true)}>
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
  const [explanation, setExplanation] = useState(q.explanation)
  const dirty = JSON.stringify(draft) !== JSON.stringify(saved)
  const open = openReports(q)
  const resolved = q.reports.filter((r) => r.status === 'RESOLVED')

  const save = async () => {
    try {
      const updated = await api.updateQuestion(q.id, { ...draft, answer: draft.answer || null })
      setSaved(draft)
      // The backend drops an explanation written for other options or another answer.
      const dropped = explanation !== null && updated.explanation === null
      setStatus(dropped ? 'Đã lưu. Giải thích cũ bị xóa vì đáp án hoặc lựa chọn đã đổi.' : 'Đã lưu')
      setExplanation(updated.explanation)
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
    <div
      className={cn(
        'space-y-3 rounded-xl border p-3 sm:p-4',
        open.length
          ? 'border-rose-300 border-l-4 border-l-rose-500 bg-rose-50/60 dark:border-rose-900 dark:bg-rose-950/30'
          : !draft.answer
            ? 'border-amber-300 bg-amber-50/60 dark:border-amber-900 dark:bg-amber-950/30'
            : 'border-slate-200 dark:border-slate-700',
      )}
    >
      <div className="flex flex-wrap items-center gap-2">
        <strong className="text-sm">Câu {q.number}</strong>
        {open.length > 0 && <span className="flag-pill">⚑ {open.length} báo lỗi</span>}
        {!draft.answer && <span className="badge badge-amber">Chưa có đáp án</span>}
        <button className="btn-link-danger ml-auto text-xs" onClick={remove}>
          Xóa câu
        </button>
      </div>
      <QuestionForm value={draft} onChange={setDraft} name={`ans-${q.id}`} />
      {(dirty || status) && (
        <div className="flex flex-wrap items-center gap-2">
          {dirty && (
            <button className="btn btn-primary btn-sm" onClick={save}>
              Lưu câu {q.number}
            </button>
          )}
          {status && <span className="muted text-xs">{status}</span>}
        </div>
      )}
      <ExplanationEditor questionId={q.id} value={explanation} onSaved={setExplanation} />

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
        <div className="text-xs">
          <button className="btn-link text-xs" onClick={() => setShowResolved(!showResolved)}>
            {showResolved ? 'Ẩn' : 'Xem'} {resolved.length} báo lỗi đã xử lý
          </button>
          {showResolved &&
            resolved.map((r) => (
              <div
                key={r.id}
                className="muted mt-2 flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 dark:border-slate-700"
              >
                <span className="flex-1">{r.reason}</span>
                <button className="btn-link text-xs" onClick={() => setReportStatus(r, false)}>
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
    ...LETTERS.map(
      (l) =>
        [`(${l})`, r[`suggestedOption${l}` as 'suggestedOptionA'], q[`option${l}` as 'optionA']] as [
          string,
          string | null,
          string,
        ],
    ),
    ['Đáp án', r.suggestedAnswer, q.answer],
  ]
  const changes = suggested.filter(([, s, cur]) => s !== null && s !== cur)
  return (
    <div className="space-y-2 rounded-xl border border-dashed border-rose-300 bg-white p-3 text-sm dark:border-rose-800 dark:bg-slate-900">
      <div>
        <span className="font-semibold text-rose-700 dark:text-rose-400">⚑ Lý do:</span> {r.reason}
        <span className="muted ml-1 text-xs">· {new Date(r.createdAt).toLocaleString('vi-VN')}</span>
      </div>
      {changes.length > 0 ? (
        <ul className="space-y-1 text-xs">
          {changes.map(([label, s, cur]) => (
            <li key={label} className="flex flex-wrap gap-1.5">
              <span className="w-12 shrink-0 font-medium">{label}</span>
              <del className="text-rose-600 dark:text-rose-400">{cur || '(trống)'}</del>
              <span className="muted">→</span>
              <ins className="font-semibold text-emerald-700 no-underline dark:text-emerald-400">{s}</ins>
            </li>
          ))}
        </ul>
      ) : (
        <p className="muted text-xs">Không đề xuất thay đổi nội dung câu hỏi.</p>
      )}
      {r.suggestedPassage && <p className="muted text-xs">Có đề xuất sửa đoạn văn.</p>}
      <div className="flex flex-wrap gap-2 pt-1">
        {changes.length > 0 && (
          <button className="btn btn-sm" onClick={onApply}>
            Áp dụng đề xuất
          </button>
        )}
        {r.suggestedPassage && (
          <button className="btn btn-sm" onClick={onApplyPassage}>
            Áp dụng đoạn văn đề xuất
          </button>
        )}
        <button className="btn btn-primary btn-sm" onClick={onResolve}>
          Đánh dấu đã xử lý
        </button>
      </div>
    </div>
  )
}
