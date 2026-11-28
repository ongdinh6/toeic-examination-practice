import { useState } from 'react'
import { api, type QuestionFields } from '../api'
import Modal from './Modal'
import QuestionForm from './QuestionForm'

/**
 * Report a wrong or broken question. The form starts with the question as it is now, so the
 * learner can correct it in place; the reason is required.
 */
export default function ReportDialog({
  questionId,
  examId,
  displayNumber,
  initial,
  passage,
  onClose,
  onSent,
}: {
  questionId: number
  examId: number | null
  displayNumber: number
  initial: QuestionFields
  /** The group's passage as stored, or null for Part 5. */
  passage: string | null
  onClose: () => void
  onSent: () => void
}) {
  const [reason, setReason] = useState('')
  const [fields, setFields] = useState(initial)
  const [passageDraft, setPassageDraft] = useState(passage ?? '')
  const [editPassage, setEditPassage] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)

  const send = async () => {
    if (!reason.trim()) {
      setError('Hãy nhập lý do')
      return
    }
    setSending(true)
    setError(null)
    try {
      await api.reportQuestion(questionId, {
        examId,
        reason,
        suggestedPrompt: fields.prompt,
        suggestedOptionA: fields.optionA,
        suggestedOptionB: fields.optionB,
        suggestedOptionC: fields.optionC,
        suggestedOptionD: fields.optionD,
        suggestedAnswer: fields.answer,
        // Only send a passage when it was actually changed.
        suggestedPassage: editPassage && passageDraft !== (passage ?? '') ? passageDraft : null,
      })
      onSent()
    } catch (e) {
      setError((e as Error).message)
      setSending(false)
    }
  }

  return (
    <Modal title={`Báo lỗi câu ${displayNumber}`} onClose={onClose}>
      <div className="space-y-5">
        <label className="label">
          <span>
            Lý do <span className="text-rose-600">*</span>
          </span>
          <textarea
            className="field"
            rows={3}
            autoFocus
            placeholder="Ví dụ: đáp án đúng phải là C; lựa chọn (B) bị thiếu chữ; đoạn văn sai chính tả…"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
          />
        </label>
        <div className="space-y-2">
          <div className="text-sm font-medium text-slate-700 dark:text-slate-300">Bản sửa đề xuất (sửa trực tiếp phần sai)</div>
          <QuestionForm value={fields} onChange={setFields} name={`report-${questionId}`} />
          {!initial.answer && (
            <p className="muted text-xs">Bài chưa nộp nên đáp án đang ẩn. Chọn đáp án bạn cho là đúng (không bắt buộc).</p>
          )}
        </div>
        {passage !== null && (
          <div className="space-y-2">
            <label className="flex items-center gap-2 text-sm">
              <input
                type="checkbox"
                className="size-4 accent-indigo-600"
                checked={editPassage}
                onChange={(e) => setEditPassage(e.target.checked)}
              />
              Đoạn văn cũng có lỗi
            </label>
            {editPassage && (
              <textarea
                className="field font-mono text-xs"
                rows={10}
                value={passageDraft}
                onChange={(e) => setPassageDraft(e.target.value)}
              />
            )}
          </div>
        )}
        <div className="flex flex-wrap items-center gap-2 border-t border-slate-200 pt-4 dark:border-slate-800">
          {error && <span className="error-text mr-auto">{error}</span>}
          <button className="btn ml-auto" onClick={onClose}>
            Hủy
          </button>
          <button className="btn btn-primary" onClick={send} disabled={sending}>
            {sending ? 'Đang gửi…' : 'Gửi báo lỗi'}
          </button>
        </div>
      </div>
    </Modal>
  )
}
