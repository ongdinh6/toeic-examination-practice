import { useEffect, useRef, useState } from 'react'
import { api, EMPTY_QUESTION, GROUP_TYPE_LABEL, type GroupType, type QuestionFields } from '../api'
import QuestionForm from './QuestionForm'

/** Write a new section by hand: a Part 5 question, or a passage with several questions. */
export default function NewSectionForm({
  testId,
  part,
  focusKey,
  onCreated,
  onCancel,
}: {
  testId: number
  part: number
  /** Changes every time the user asks to add a section, so the form scrolls into view and takes focus again. */
  focusKey: number
  onCreated: () => void
  onCancel: () => void
}) {
  const [groupType, setGroupType] = useState<GroupType>(part === 5 ? 'SINGLE' : 'PASSAGE')
  const [title, setTitle] = useState('')
  const [passage, setPassage] = useState('')
  const [questions, setQuestions] = useState<QuestionFields[]>([{ ...EMPTY_QUESTION }])
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const formRef = useRef<HTMLElement>(null)

  useEffect(() => {
    const form = formRef.current
    if (!form) return
    form.scrollIntoView({ behavior: 'smooth', block: 'start' })
    form.querySelector<HTMLElement>('input, textarea')?.focus({ preventScroll: true })
  }, [focusKey, part])

  const setQuestion = (i: number, q: QuestionFields) => setQuestions(questions.map((x, j) => (i === j ? q : x)))

  const save = async () => {
    setSaving(true)
    setError(null)
    try {
      await api.createGroup(testId, { part, groupType, title, passage, questions })
      onCreated()
    } catch (e) {
      setError((e as Error).message)
      setSaving(false)
    }
  }

  return (
    <section ref={formRef} className="card scroll-mt-24 border-2 border-indigo-500 dark:border-indigo-500">
      <h3 className="mb-4 text-lg">Thêm section mới vào Part {part}</h3>
      <div className="space-y-4">
        {part !== 5 && (
          <>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-[180px_1fr]">
              <label className="label">
                Loại
                <select className="field" value={groupType} onChange={(e) => setGroupType(e.target.value as GroupType)}>
                  {(part === 6 ? ['PASSAGE'] : ['PASSAGE', 'DOUBLE', 'TRIPLE']).map((t) => (
                    <option key={t} value={t}>
                      {GROUP_TYPE_LABEL[t as GroupType]}
                    </option>
                  ))}
                </select>
              </label>
              <label className="label">
                Tiêu đề
                <input
                  className="field"
                  placeholder="Questions 131-134 refer to the following e-mail."
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                />
              </label>
            </div>
            <label className="label">
              <span>
                Đoạn văn (Markdown).{' '}
                <span className="muted font-normal">
                  {part === 6
                    ? 'Đánh dấu chỗ trống bằng [[số câu]], ví dụ [[131]].'
                    : 'Nhiều văn bản: ngăn cách bằng dòng ---.'}
                </span>
              </span>
              <textarea
                className="field font-mono text-xs"
                rows={10}
                value={passage}
                onChange={(e) => setPassage(e.target.value)}
              />
            </label>
          </>
        )}
        {questions.map((q, i) => (
          <div key={i} className="rounded-xl bg-slate-50 p-3 sm:p-4 dark:bg-slate-800/50">
            <div className="mb-2 flex items-center">
              <strong className="text-sm">Câu {i + 1}</strong>
              {questions.length > 1 && (
                <button
                  className="btn-link-danger ml-auto"
                  onClick={() => setQuestions(questions.filter((_, j) => j !== i))}
                >
                  Bỏ câu này
                </button>
              )}
            </div>
            <QuestionForm
              value={q}
              onChange={(v) => setQuestion(i, v)}
              name={`new-${i}`}
              promptPlaceholder={part === 5 ? 'Câu có chỗ trống, ví dụ: The report was ------- yesterday.' : undefined}
            />
          </div>
        ))}
        <p className="muted text-xs">Số câu được đánh tiếp theo số lớn nhất hiện có trong đề.</p>
        {error && <p className="error-text">{error}</p>}
        <div className="flex flex-wrap gap-2">
          {part !== 5 && (
            <button className="btn" onClick={() => setQuestions([...questions, { ...EMPTY_QUESTION }])}>
              + Thêm câu
            </button>
          )}
          <button className="btn ml-auto" onClick={onCancel}>
            Hủy
          </button>
          <button className="btn btn-primary" onClick={save} disabled={saving}>
            {saving ? 'Đang lưu…' : 'Lưu section'}
          </button>
        </div>
      </div>
    </section>
  )
}
