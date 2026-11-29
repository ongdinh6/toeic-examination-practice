import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { ApiError, auth as authApi, type UsernameCheck } from '../api'
import { useAuth } from '../auth'
import { cn } from '../cn'

/**
 * Shows a login form in place of the page until someone is logged in. The tests come from copyrighted books, so
 * every page needs an account: learners can register their own (each gets a separate study journal); `admin` pages
 * (library, learners) need the admin account.
 */
export default function RequireLogin({ admin = false, children }: { admin?: boolean; children: ReactNode }) {
  const { me } = useAuth()
  if (me === null) return <p className="muted">Đang kiểm tra đăng nhập…</p>
  if (!me.authenticated) return <LoginGate admin={admin} />
  if (admin && me.role !== 'ADMIN') return <AdminOnly />
  return <>{children}</>
}

function AdminOnly() {
  const { logout } = useAuth()
  return (
    <section className="card mx-auto mt-4 w-full max-w-md text-center sm:mt-10">
      <div className="mx-auto mb-3 grid size-12 place-items-center rounded-2xl bg-amber-50 text-2xl dark:bg-amber-950">
        🔒
      </div>
      <h1 className="text-xl">Chỉ dành cho quản trị viên</h1>
      <p className="muted mt-1 text-sm">
        Tài khoản học viên không dùng được trang này. Đăng xuất rồi đăng nhập bằng tài khoản quản trị.
      </p>
      <button type="button" className="btn mt-5" onClick={logout}>
        Đăng xuất
      </button>
    </section>
  )
}

function LoginGate({ admin }: { admin: boolean }) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  return (
    <section className="card mx-auto mt-4 w-full max-w-md sm:mt-10">
      <div className="mb-5 text-center">
        <div className="mx-auto mb-3 grid size-12 place-items-center rounded-2xl bg-indigo-50 text-2xl dark:bg-indigo-950">
          🔒
        </div>
        <h1 className="text-xl">{admin ? 'Khu vực quản trị' : 'Luyện TOEIC Reading'}</h1>
        <p className="muted mt-1 text-sm">
          {admin
            ? 'Đăng nhập bằng tài khoản quản trị để quản lý đề và học viên.'
            : 'Mỗi tài khoản có nhật ký học tập riêng: lịch sử làm bài và câu nào bạn đã gặp.'}
        </p>
      </div>
      {!admin && (
        <div role="tablist" className="mb-5 grid grid-cols-2 gap-1 rounded-xl bg-slate-100 p-1 dark:bg-slate-800">
          {(
            [
              ['login', 'Đăng nhập'],
              ['register', 'Đăng ký'],
            ] as const
          ).map(([value, label]) => (
            <button
              key={value}
              type="button"
              role="tab"
              aria-selected={mode === value}
              onClick={() => setMode(value)}
              className={cn(
                'cursor-pointer rounded-lg py-2 text-sm font-medium transition',
                mode === value
                  ? 'bg-white text-slate-900 shadow-sm dark:bg-slate-900 dark:text-white'
                  : 'text-slate-500 hover:text-slate-800 dark:text-slate-400 dark:hover:text-white',
              )}
            >
              {label}
            </button>
          ))}
        </div>
      )}
      {mode === 'login' || admin ? <LoginForm /> : <RegisterForm />}
    </section>
  )
}

function ErrorBox({ children }: { children: ReactNode }) {
  return (
    <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-950 dark:text-rose-300">
      {children}
    </p>
  )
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
    <form className="space-y-4" onSubmit={submit}>
      <label className="label">
        Tên đăng nhập
        <input
          className="field"
          autoComplete="username"
          autoCapitalize="none"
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
      {error && <ErrorBox>{error}</ErrorBox>}
      <button type="submit" className="btn btn-primary w-full py-2.5" disabled={busy}>
        {busy ? 'Đang đăng nhập…' : 'Đăng nhập'}
      </button>
    </form>
  )
}

const MIN_PASSWORD = 6

function RegisterForm() {
  const { register } = useAuth()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [check, setCheck] = useState<UsernameCheck | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  // Check the name shortly after the learner stops typing.
  const wanted = username.trim().toLowerCase()
  useEffect(() => {
    if (wanted.length < 3) return
    let cancelled = false
    const t = setTimeout(() => {
      authApi
        .checkUsername(wanted)
        .then((c) => !cancelled && setCheck(c))
        .catch(() => undefined)
    }, 400)
    return () => {
      cancelled = true
      clearTimeout(t)
    }
  }, [wanted])
  const current = check && check.username === wanted ? check : null

  const passwordProblem =
    password.length > 0 && password.length < MIN_PASSWORD
      ? `Mật khẩu cần ít nhất ${MIN_PASSWORD} ký tự`
      : confirm.length > 0 && confirm !== password
        ? 'Hai mật khẩu chưa khớp'
        : null

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (password !== confirm) {
      setError('Hai mật khẩu chưa khớp')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await register(wanted, password)
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && Array.isArray(err.data?.suggestions)) {
        setCheck({
          username: wanted,
          available: false,
          message: err.message,
          suggestions: err.data.suggestions as string[],
        })
      } else {
        setError((err as Error).message)
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="space-y-4" onSubmit={submit}>
      <div>
        <label className="label">
          Tên đăng nhập
          <input
            className="field"
            autoComplete="username"
            autoCapitalize="none"
            autoFocus
            required
            minLength={3}
            maxLength={30}
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            aria-describedby="username-hint"
          />
        </label>
        <div id="username-hint" className="mt-1.5 text-xs" aria-live="polite">
          {wanted.length < 3 ? (
            <span className="muted">3–30 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới.</span>
          ) : !current ? (
            <span className="muted">Đang kiểm tra…</span>
          ) : current.available ? (
            <span className="text-emerald-700 dark:text-emerald-400">✓ Tên này dùng được</span>
          ) : (
            <span className="text-rose-700 dark:text-rose-400">{current.message}</span>
          )}
        </div>
        {current && !current.available && current.suggestions.length > 0 && (
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <span className="muted text-xs">Gợi ý:</span>
            {current.suggestions.map((s) => (
              <button
                key={s}
                type="button"
                onClick={() => setUsername(s)}
                className="cursor-pointer rounded-full border border-indigo-300 bg-indigo-50 px-3 py-1 text-xs font-medium text-indigo-800 transition hover:bg-indigo-100 dark:border-indigo-800 dark:bg-indigo-950 dark:text-indigo-200 dark:hover:bg-indigo-900"
              >
                {s}
              </button>
            ))}
          </div>
        )}
      </div>
      <label className="label">
        Mật khẩu
        <input
          className="field"
          type="password"
          autoComplete="new-password"
          required
          minLength={MIN_PASSWORD}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
      </label>
      <label className="label">
        Nhập lại mật khẩu
        <input
          className="field"
          type="password"
          autoComplete="new-password"
          required
          value={confirm}
          onChange={(e) => setConfirm(e.target.value)}
        />
      </label>
      {passwordProblem && <p className="text-xs text-rose-700 dark:text-rose-400">{passwordProblem}</p>}
      {error && <ErrorBox>{error}</ErrorBox>}
      <button
        type="submit"
        className="btn btn-primary w-full py-2.5"
        disabled={busy || (current !== null && !current.available) || passwordProblem !== null}
      >
        {busy ? 'Đang tạo tài khoản…' : 'Tạo tài khoản'}
      </button>
    </form>
  )
}
