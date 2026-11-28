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
      <div className="form">
        <label>
          Lý do <span className="error">*</span>
          <textarea
            className="plain"
            rows={3}
            autoFocus
            placeholder="Ví dụ: đáp án đúng phải là C; lựa chọn (B) bị thiếu chữ; đoạn văn sai chính tả…"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
          />
        </label>
        <div>
          <div className="label">Bản sửa đề xuất (sửa trực tiếp phần sai)</div>
          <QuestionForm value={fields} onChange={setFields} name={`report-${questionId}`} />
          {!initial.answer && (
            <div className="muted small-text">Bài chưa nộp nên đáp án đang ẩn. Chọn đáp án bạn cho là đúng (không bắt buộc).</div>
          )}
        </div>
        {passage !== null && (
          <div>
            <label className="inline">
              <input type="checkbox" checked={editPassage} onChange={(e) => setEditPassage(e.target.checked)} />
              Đoạn văn cũng có lỗi
            </label>
            {editPassage && (
              <textarea rows={10} value={passageDraft} onChange={(e) => setPassageDraft(e.target.value)} />
            )}
          </div>
        )}
        <div className="row">
          <button className="primary" onClick={send} disabled={sending}>
            {sending ? 'Đang gửi…' : 'Gửi báo lỗi'}
          </button>
          <button onClick={onClose}>Hủy</button>
          {error && <span className="error">{error}</span>}
        </div>
      </div>
    </Modal>
  )
}
