import { useState, type FormEvent, type ReactNode } from 'react'
import { useAuth } from '../auth'

/** Shows a login form in place of the page until the admin is logged in. */
export default function RequireLogin({ children }: { children: ReactNode }) {
  const { me } = useAuth()
  if (me === null) return <p className="muted">Đang kiểm tra đăng nhập…</p>
  if (!me.authenticated) return <LoginForm />
  return <>{children}</>
}

function LoginForm() {
  const { login } = useAuth()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await login(username, password)
    } catch (err) {
      setError((err as Error).message)
      setPassword('')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="card mx-auto mt-4 w-full max-w-md sm:mt-10">
      <div className="mb-6 text-center">
        <div className="mx-auto mb-3 grid size-12 place-items-center rounded-2xl bg-indigo-50 text-2xl dark:bg-indigo-950">
          🔒
        </div>
        <h1 className="text-xl">Thư viện đề</h1>
        <p className="muted mt-1 text-sm">Đăng nhập để import, duyệt và sửa đề.</p>
      </div>
      <form className="space-y-4" onSubmit={submit}>
        <label className="label">
          Tên đăng nhập
          <input
            className="field"
            autoComplete="username"
            autoFocus
            required
            value={username}
            onChange={(e) => setUsername(e.target.value)}
          />
        </label>
        <label className="label">
          Mật khẩu
          <input
            className="field"
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        {error && (
          <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-950 dark:text-rose-300">
            {error}
          </p>
        )}
        <button type="submit" className="btn btn-primary w-full py-2.5" disabled={busy}>
          {busy ? 'Đang đăng nhập…' : 'Đăng nhập'}
        </button>
      </form>
    </section>
  )
}
