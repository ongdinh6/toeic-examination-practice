import { useState, type FormEvent } from 'react'
import { cn } from '../cn'

const MIN_PASSWORD = 6

/**
 * New password + confirmation, with the current password first when `askCurrent`. Calls `onSave` with the values;
 * a rejected promise shows its message.
 */
export default function PasswordForm({
  askCurrent,
  submitLabel,
  onSave,
  className,
}: {
  askCurrent: boolean
  submitLabel: string
  onSave: (current: string, next: string) => Promise<void>
  className?: string
}) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [done, setDone] = useState(false)

  const problem =
    next.length > 0 && next.length < MIN_PASSWORD
      ? `Mật khẩu cần ít nhất ${MIN_PASSWORD} ký tự`
      : confirm.length > 0 && confirm !== next
        ? 'Hai mật khẩu chưa khớp'
        : null

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (problem || next !== confirm) return
    setBusy(true)
    setError(null)
    setDone(false)
    try {
      await onSave(current, next)
      setCurrent('')
      setNext('')
      setConfirm('')
      setDone(true)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className={cn('space-y-3', className)} onSubmit={submit}>
      {askCurrent && (
        <label className="label">
          Mật khẩu hiện tại
          <input
            className="field"
            type="password"
            autoComplete="current-password"
            required
            value={current}
            onChange={(e) => setCurrent(e.target.value)}
          />
        </label>
      )}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <label className="label">
          Mật khẩu mới
          <input
            className="field"
            type="password"
            autoComplete="new-password"
            required
            minLength={MIN_PASSWORD}
            value={next}
            onChange={(e) => setNext(e.target.value)}
          />
        </label>
        <label className="label">
          Nhập lại mật khẩu mới
          <input
            className="field"
            type="password"
            autoComplete="new-password"
            required
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
          />
        </label>
      </div>
      {problem && <p className="text-xs text-rose-700 dark:text-rose-400">{problem}</p>}
      {error && <p className="error-text text-sm">{error}</p>}
      {done && (
        <p className="text-sm text-emerald-700 dark:text-emerald-400" role="status">
          ✓ Đã đổi mật khẩu
        </p>
      )}
      <button type="submit" className="btn btn-primary" disabled={busy || problem !== null}>
        {busy ? 'Đang lưu…' : submitLabel}
      </button>
    </form>
  )
}
