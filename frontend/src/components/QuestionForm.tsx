import { LETTERS, type QuestionFields } from '../api'

/** Stem, options A–D and a radio for the correct answer. Shared by edit, add and report forms. */
export default function QuestionForm({
  value,
  onChange,
  name,
  promptPlaceholder = 'Đề bài (để trống nếu câu không có đề, ví dụ Part 6)',
}: {
  value: QuestionFields
  onChange: (v: QuestionFields) => void
  /** Unique per form, groups the answer radios. */
  name: string
  promptPlaceholder?: string
}) {
  return (
    <div className="question-form">
      <input
        className="grow"
        placeholder={promptPlaceholder}
        value={value.prompt}
        onChange={(e) => onChange({ ...value, prompt: e.target.value })}
      />
      {LETTERS.map((letter) => {
        const key = `option${letter}` as 'optionA'
        return (
          <label className="inline option-edit" key={letter}>
            <input
              type="radio"
              name={name}
              checked={value.answer === letter}
              onChange={() => onChange({ ...value, answer: letter })}
              title="Đáp án đúng"
            />
            ({letter})
            <input value={value[key]} onChange={(e) => onChange({ ...value, [key]: e.target.value })} />
          </label>
        )
      })}
      <div className="muted small-text">Chọn nút tròn cạnh đáp án đúng.</div>
    </div>
  )
}
