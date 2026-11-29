import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { learners, type LearnerDetail, type LearnerSummary } from '../api'
import { useAuth } from '../auth'
import { cn } from '../cn'
import Avatar from '../components/Avatar'
import JournalView, { StatTiles } from '../components/Journal'
import PasswordForm from '../components/PasswordFields'
import { useCrumb } from '../crumbs'
import { fmt, fmtDate, scoreBadge } from '../format'

/** Admin: registered accounts, each one's profile and study journal, locking and admin rights. */
export default function Learners() {
  const id = useParams().id
  return id ? <LearnerProfile id={Number(id)} /> : <LearnerList />
}

/** The admin's own row, when the admin is a registered account: no lock / role buttons there. */
function useIsSelf(l: LearnerSummary) {
  const { me } = useAuth()
  return !!me?.registered && me.username === l.username
}

function StatusBadge({ locked }: { locked: boolean }) {
  return locked ? <span className="badge badge-red">Đã khóa</span> : <span className="badge badge-green">Hoạt động</span>
}

function RoleBadge({ role }: { role: LearnerSummary['role'] }) {
  return role === 'ADMIN' ? <span className="badge badge-indigo">Quản trị</span> : <span className="badge">Học viên</span>
}

function LockButton({ learner, onChange }: { learner: LearnerSummary; onChange: (l: LearnerSummary) => void }) {
  const [busy, setBusy] = useState(false)
  if (useIsSelf(learner)) return null
  const toggle = async () => {
    const lock = !learner.locked
    if (lock && !confirm(`Khóa tài khoản "${learner.username}"? Người này sẽ bị đăng xuất và không đăng nhập được nữa.`))
      return
    setBusy(true)
    try {
      onChange(await learners.setLocked(learner.id, lock))
    } catch (e) {
      alert((e as Error).message)
    } finally {
      setBusy(false)
    }
  }
  return (
    <button className={cn('btn btn-sm', !learner.locked && 'btn-danger')} onClick={toggle} disabled={busy}>
      {learner.locked ? 'Mở khóa' : 'Khóa'}
    </button>
  )
}

function RoleButton({ learner, onChange }: { learner: LearnerSummary; onChange: (l: LearnerSummary) => void }) {
  const [busy, setBusy] = useState(false)
  if (useIsSelf(learner)) return null
  const admin = learner.role === 'ADMIN'
  const toggle = async () => {
    const msg = admin
      ? `Bỏ quyền quản trị của "${learner.username}"? Tài khoản trở lại thành học viên.`
      : `Cấp quyền quản trị cho "${learner.username}"? Người này sẽ import, sửa, publish đề và quản lý học viên được.`
    if (!confirm(msg)) return
    setBusy(true)
    try {
      onChange(await learners.setRole(learner.id, admin ? 'LEARNER' : 'ADMIN'))
    } catch (e) {
      alert((e as Error).message)
    } finally {
      setBusy(false)
    }
  }
  return (
    <button className="btn btn-sm" onClick={toggle} disabled={busy}>
      {admin ? 'Bỏ quyền quản trị' : 'Cấp quyền quản trị'}
    </button>
  )
}

function LearnerList() {
  const [list, setList] = useState<LearnerSummary[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')

  useEffect(() => {
    learners
      .list()
      .then(setList)
      .catch((e) => setError(e.message))
  }, [])

  const replace = (l: LearnerSummary) => setList((xs) => xs?.map((x) => (x.id === l.id ? l : x)) ?? null)
  const shown = list?.filter((l) => l.username.includes(query.trim().toLowerCase())) ?? []

  return (
    <section className="card">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-xl">Học viên</h1>
          <p className="muted mt-1 text-sm">
            Các tài khoản tự đăng ký. Bấm vào tên để mở hồ sơ: nhật ký học tập, quyền, khóa tài khoản, đặt lại mật khẩu.
            Tài khoản quản trị và tài khoản luyện đề dùng chung (trong cấu hình) không nằm trong danh sách này.
          </p>
        </div>
        <input
          className="field sm:w-60"
          placeholder="Tìm theo tên…"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="Tìm học viên"
        />
      </div>
      {error && <p className="error-text mt-4">{error}</p>}
      {list === null && !error ? (
        <p className="muted mt-4 text-sm">Đang tải…</p>
      ) : list && list.length === 0 ? (
        <p className="muted mt-4 text-sm">Chưa có học viên nào đăng ký.</p>
      ) : (
        <div className="table-wrap mt-4">
          <table className="table">
            <thead>
              <tr>
                <th>Tài khoản</th>
                <th>Đăng ký</th>
                <th>Đăng nhập gần nhất</th>
                <th>Bài đã nộp</th>
                <th>Điểm TB</th>
                <th>Trạng thái</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {shown.map((l) => (
                <tr key={l.id}>
                  <td>
                    <Link to={`/learners/${l.id}`} className="flex items-center gap-2.5">
                      <Avatar avatar={l.avatar} />
                      <span className="min-w-0">
                        <span className="block truncate font-medium text-indigo-700 hover:underline dark:text-indigo-300">
                          {l.username}
                        </span>
                        {l.role === 'ADMIN' && <span className="muted text-xs">Quản trị</span>}
                      </span>
                    </Link>
                  </td>
                  <td className="muted">{fmtDate(l.createdAt)}</td>
                  <td className="muted">{fmt(l.lastLoginAt)}</td>
                  <td>
                    {l.submittedCount}
                    <span className="muted"> / {l.examCount}</span>
                  </td>
                  <td>
                    {l.averagePercent === null ? (
                      <span className="muted">—</span>
                    ) : (
                      <span className={cn('badge', scoreBadge(l.averagePercent))}>{l.averagePercent}%</span>
                    )}
                  </td>
                  <td>
                    <StatusBadge locked={l.locked} />
                  </td>
                  <td className="text-right">
                    <LockButton learner={l} onChange={replace} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {list && shown.length === 0 && <p className="muted px-3 py-4 text-sm">Không có học viên nào khớp.</p>}
        </div>
      )}
    </section>
  )
}

function LearnerProfile({ id }: { id: number }) {
  const [detail, setDetail] = useState<LearnerDetail | null>(null)
  const [error, setError] = useState<string | null>(null)
  useCrumb(detail?.learner.username)

  useEffect(() => {
    learners
      .get(id)
      .then(setDetail)
      .catch((e) => setError(e.message))
  }, [id])

  if (error) return <p className="error-text">{error}</p>
  if (!detail) return <p className="muted">Đang tải…</p>
  const { learner: l, journal } = detail
  const update = (nl: LearnerSummary) => setDetail({ ...detail, learner: nl })

  return (
    <div className="space-y-6">
      <section className="card">
        <div className="flex flex-wrap items-start gap-4">
          <Avatar avatar={l.avatar} size="lg" />
          <div className="min-w-0 flex-1">
            <h1 className="flex flex-wrap items-center gap-2 text-xl">
              <span className="truncate">{l.username}</span>
              <RoleBadge role={l.role} />
              <StatusBadge locked={l.locked} />
            </h1>
            <p className="muted mt-1 text-sm">
              Đăng ký {fmtDate(l.createdAt)} · Đăng nhập gần nhất {fmt(l.lastLoginAt)}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <RoleButton learner={l} onChange={update} />
            <LockButton learner={l} onChange={update} />
          </div>
        </div>
        <div className="mt-5">
          <StatTiles {...l} />
        </div>
      </section>

      <JournalView journal={journal} />

      <section className="card">
        <h2 className="text-lg">Đặt lại mật khẩu</h2>
        <p className="muted mt-1 text-sm">
          Dùng khi học viên quên mật khẩu. Học viên bị đăng xuất khỏi mọi thiết bị và đăng nhập lại bằng mật khẩu mới.
        </p>
        <PasswordForm
          className="mt-4"
          askCurrent={false}
          submitLabel="Đặt mật khẩu mới"
          onSave={(_, next) => learners.resetPassword(l.id, next)}
        />
      </section>
    </div>
  )
}
