import { useEffect, useState } from 'react'
import { profile as profileApi, type Profile as ProfileData } from '../api'
import { useAuth } from '../auth'
import { AVATARS } from '../avatars'
import { cn } from '../cn'
import Avatar from '../components/Avatar'
import JournalView, { StatTiles } from '../components/Journal'
import PasswordForm from '../components/PasswordFields'
import { fmt, fmtDate } from '../format'

/** The logged-in account's own profile: icon, password, study journal. */
export default function Profile() {
  const { refresh } = useAuth()
  const [data, setData] = useState<ProfileData | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState<string | null>(null)

  useEffect(() => {
    profileApi
      .get()
      .then(setData)
      .catch((e) => setError(e.message))
  }, [])

  if (error && !data) return <p className="error-text">{error}</p>
  if (!data) return <p className="muted">Đang tải…</p>

  const pick = async (key: string) => {
    if (key === data.avatar) return
    setSaving(key)
    setError(null)
    try {
      setData(await profileApi.setAvatar(key))
      await refresh() // the icon in the header
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setSaving(null)
    }
  }

  const a = data.account
  return (
    <div className="space-y-6">
      <section className="card">
        <div className="flex flex-wrap items-center gap-4">
          <Avatar avatar={data.avatar} size="lg" />
          <div className="min-w-0">
            <h1 className="flex flex-wrap items-center gap-2 text-xl">
              <span className="truncate">{data.username}</span>
              {data.role === 'ADMIN' ? (
                <span className="badge badge-indigo">Quản trị</span>
              ) : (
                <span className="badge">Học viên</span>
              )}
            </h1>
            <p className="muted mt-1 text-sm">
              {a
                ? `Đăng ký ${fmtDate(a.createdAt)} · Đăng nhập gần nhất ${fmt(a.lastLoginAt)}`
                : 'Tài khoản trong cấu hình máy chủ'}
            </p>
          </div>
        </div>
        {a && (
          <div className="mt-5">
            <StatTiles {...a} />
          </div>
        )}
      </section>

      {data.registered ? (
        <>
          <section className="card">
            <h2 className="text-lg">Biểu tượng</h2>
            <p className="muted mt-1 text-sm">Chọn con vật đại diện cho bạn.</p>
            <div className="mt-4 grid grid-cols-5 gap-2 sm:grid-cols-10">
              {data.avatars.map((key) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => pick(key)}
                  disabled={saving !== null}
                  title={AVATARS[key]?.name}
                  aria-label={AVATARS[key]?.name ?? key}
                  aria-pressed={key === data.avatar}
                  className={cn(
                    'grid aspect-square cursor-pointer place-items-center rounded-xl border-2 text-2xl transition sm:text-3xl',
                    key === data.avatar
                      ? 'border-indigo-600 bg-indigo-50 dark:bg-indigo-950/60'
                      : 'border-transparent bg-slate-50 hover:border-slate-300 dark:bg-slate-800/60 dark:hover:border-slate-600',
                    saving === key && 'animate-pulse',
                  )}
                >
                  {AVATARS[key]?.emoji ?? '🐾'}
                </button>
              ))}
            </div>
            {error && <p className="error-text mt-3 text-sm">{error}</p>}
          </section>

          <section className="card">
            <h2 className="text-lg">Đổi mật khẩu</h2>
            <p className="muted mt-1 text-sm">Sau khi đổi, các thiết bị khác đang đăng nhập tài khoản này sẽ bị đăng xuất.</p>
            <PasswordForm
              className="mt-4"
              askCurrent
              submitLabel="Đổi mật khẩu"
              onSave={(current, next) => profileApi.changePassword(current, next)}
            />
          </section>

          {data.journal && <JournalView journal={data.journal} />}
        </>
      ) : (
        <section className="card">
          <h2 className="text-lg">Đổi mật khẩu</h2>
          <p className="muted mt-1 text-sm">
            Tài khoản này được khai báo trong cấu hình máy chủ, nên không đổi mật khẩu trong ứng dụng được. Đổi
            <code className="mx-1">app.admin.password</code>/<code className="mx-1">app.learner.password</code>
            trong <code>application-local.properties</code> (trên Render: biến môi trường <code>ADMIN_PASSWORD</code> /
            <code className="ml-1">LEARNER_PASSWORD</code>) rồi khởi động lại.
          </p>
        </section>
      )}
    </div>
  )
}
