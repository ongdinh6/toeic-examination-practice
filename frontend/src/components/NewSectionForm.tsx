import { useState } from 'react'
import { api, EMPTY_QUESTION, GROUP_TYPE_LABEL, type GroupType, type QuestionFields } from '../api'
import QuestionForm from './QuestionForm'

/** Write a new section by hand: a Part 5 question, or a passage with several questions. */
export default function NewSectionForm({
  testId,
  part,
  onCreated,
  onCancel,
}: {
  testId: number
  part: number
  onCreated: () => void
  onCancel: () => void
}) {
  const [groupType, setGroupType] = useState<GroupType>(part === 5 ? 'SINGLE' : 'PASSAGE')
  const [title, setTitle] = useState('')
  const [passage, setPassage] = useState('')
  const [questions, setQuestions] = useState<QuestionFields[]>([{ ...EMPTY_QUESTION }])
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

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
    <section className="card new-section">
      <h3>Thêm section mới vào Part {part}</h3>
      <div className="form">
        {part !== 5 && (
          <>
            <div className="row">
              <label>
                Loại
                <select value={groupType} onChange={(e) => setGroupType(e.target.value as GroupType)}>
                  {(part === 6 ? ['PASSAGE'] : ['PASSAGE', 'DOUBLE', 'TRIPLE']).map((t) => (
                    <option key={t} value={t}>
                      {GROUP_TYPE_LABEL[t as GroupType]}
                    </option>
                  ))}
                </select>
              </label>
              <label className="grow">
                Tiêu đề
                <input
                  placeholder="Questions 131-134 refer to the following e-mail."
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                />
              </label>
            </div>
            <label>
              Đoạn văn (Markdown).{' '}
              {part === 6 ? 'Đánh dấu chỗ trống bằng [[số câu]], ví dụ [[131]].' : 'Nhiều văn bản: ngăn cách bằng dòng ---.'}
              <textarea rows={10} value={passage} onChange={(e) => setPassage(e.target.value)} />
            </label>
          </>
        )}
        {questions.map((q, i) => (
          <div key={i} className="question">
            <div className="row">
              <strong>Câu {i + 1}</strong>
              <span className="spacer" />
              {questions.length > 1 && (
                <button className="link danger" onClick={() => setQuestions(questions.filter((_, j) => j !== i))}>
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
        <div className="row">
          {part !== 5 && <button onClick={() => setQuestions([...questions, { ...EMPTY_QUESTION }])}>+ Thêm câu</button>}
          <span className="spacer" />
          <button onClick={onCancel}>Hủy</button>
          <button className="primary" onClick={save} disabled={saving}>
            {saving ? 'Đang lưu…' : 'Lưu section'}
          </button>
        </div>
        <p className="muted small-text">Số câu được đánh tiếp theo số lớn nhất hiện có trong đề.</p>
        {error && <p className="error">{error}</p>}
      </div>
    </section>
  )
}
