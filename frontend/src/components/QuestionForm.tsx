import { LETTERS, type QuestionFields } from '../api'
import { cn } from '../cn'

/** Stem, options A–D and a radio for the correct answer. Shared by edit, add and report forms. */
export default function QuestionForm({
  value,
  onChange,
  name,
  promptPlaceholder = 'Đề bài (để trống nếu câu không có đề, ví dụ Part 6)',
  autoFocus = false,
}: {
  value: QuestionFields
  onChange: (v: QuestionFields) => void
  /** Unique per form, groups the answer radios. */
  name: string
  promptPlaceholder?: string
  autoFocus?: boolean
}) {
  return (
    <div className="space-y-2">
      <textarea
        className="field field-sizing-content min-h-10 resize-y"
        rows={1}
        placeholder={promptPlaceholder}
        value={value.prompt}
        autoFocus={autoFocus}
        onChange={(e) => onChange({ ...value, prompt: e.target.value })}
      />
      <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
        {LETTERS.map((letter) => {
          const key = `option${letter}` as 'optionA'
          const correct = value.answer === letter
          return (
            <label
              key={letter}
              className={cn(
                'flex items-center gap-2 rounded-lg border px-2 py-1.5 transition-colors',
                correct
                  ? 'border-emerald-400 bg-emerald-50 dark:border-emerald-700 dark:bg-emerald-950/50'
                  : 'border-slate-200 dark:border-slate-700',
              )}
            >
              <input
                type="radio"
                name={name}
                checked={correct}
                onChange={() => onChange({ ...value, answer: letter })}
                title="Đáp án đúng"
                className="size-4 shrink-0 accent-emerald-600"
              />
              <span className="w-6 shrink-0 text-sm font-semibold text-slate-500">({letter})</span>
              <input
                className="min-w-0 flex-1 bg-transparent py-1 text-sm outline-none"
                value={value[key]}
                placeholder={`Lựa chọn ${letter}`}
                onChange={(e) => onChange({ ...value, [key]: e.target.value })}
              />
            </label>
          )
        })}
      </div>
      <p className="muted text-xs">Chọn nút tròn cạnh đáp án đúng.</p>
    </div>
  )
}
