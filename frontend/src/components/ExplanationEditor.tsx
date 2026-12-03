import { useState } from 'react'
import { api } from '../api'
import { MarkdownText } from './Passage'

/** The stored explanation of one question on the review page: read it, or rewrite it. */
export default function ExplanationEditor({
  questionId,
  value,
  onSaved,
}: {
  questionId: number
  value: string | null
  onSaved: (v: string | null) => void
}) {
  /** null = not editing */
  const [draft, setDraft] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  const save = async () => {
    setError(null)
    try {
      onSaved((await api.updateExplanation(questionId, draft ?? '')).explanation)
      setDraft(null)
    } catch (e) {
      setError((e as Error).message)
    }
  }

  if (draft === null) {
    return (
      <div className="flex items-start gap-4 text-xs">
        {value ? (
          <details className="min-w-0 flex-1">
            <summary className="cursor-pointer font-medium text-indigo-700 dark:text-indigo-300">
              Giải thích đáp án
            </summary>
            <MarkdownText text={value} />
          </details>
        ) : (
          <span className="muted flex-1">Chưa có giải thích.</span>
        )}
        <button className="btn-link shrink-0 text-xs" onClick={() => setDraft(value ?? '')}>
          {value ? 'Sửa giải thích' : 'Viết giải thích'}
        </button>
      </div>
    )
  }
  return (
    <div className="space-y-2">
      <label className="label">
        <span>
          Giải thích <span className="muted font-normal">(Markdown; để trống để AI viết lại ở lần tạo sau)</span>
        </span>
        <textarea
          className="field font-mono text-xs"
          rows={10}
          autoFocus
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
        />
      </label>
      <div className="flex items-center gap-2">
        <button className="btn btn-primary btn-sm" onClick={save}>
          Lưu giải thích
        </button>
        <button className="btn btn-sm" onClick={() => setDraft(null)}>
          Hủy
        </button>
        {error && <span className="error-text">{error}</span>}
      </div>
    </div>
  )
}
