import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router-dom'
import { useAuth } from './auth'
import { cn } from './cn'
import Avatar from './components/Avatar'
import Breadcrumbs from './components/Breadcrumbs'
import { CrumbContext } from './crumbs'

const YEAR = new Date().getFullYear()

const navClass = ({ isActive }: { isActive: boolean }) =>
  cn(
    'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
    isActive
      ? 'bg-indigo-50 text-indigo-700 dark:bg-indigo-950 dark:text-indigo-300'
      : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white',
  )

const menuItem =
  'block w-full cursor-pointer px-4 py-2 text-left text-sm text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800'

/** The logged-in account's animal icon; opens a small menu with the profile and logout. */
function UserMenu() {
  const { me, logout } = useAuth()
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    const onDown = (e: MouseEvent) => !ref.current?.contains(e.target as Node) && setOpen(false)
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false)
    document.addEventListener('mousedown', onDown)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  if (!me?.authenticated) return null
  return (
    <div ref={ref} className="relative ml-1">
      <button
        type="button"
        onClick={() => setOpen(!open)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={`Tài khoản ${me.username}`}
        title={me.username ?? undefined}
        className="flex cursor-pointer items-center gap-2 rounded-full p-0.5 transition hover:ring-2 hover:ring-indigo-200 sm:pr-3 dark:hover:ring-indigo-900"
      >
        <Avatar avatar={me.avatar} />
        <span className="hidden max-w-32 truncate text-sm font-medium text-slate-700 sm:inline dark:text-slate-200">
          {me.username}
        </span>
      </button>
      {open && (
        <div
          role="menu"
          className="absolute right-0 z-40 mt-2 w-56 overflow-hidden rounded-xl border border-slate-200 bg-white py-1 shadow-lg dark:border-slate-700 dark:bg-slate-900"
        >
          <div className="flex items-center gap-3 border-b border-slate-100 px-4 py-3 dark:border-slate-800">
            <Avatar avatar={me.avatar} size="md" />
            <div className="min-w-0">
              <div className="truncate font-medium text-slate-900 dark:text-white">{me.username}</div>
              <div className="muted text-xs">{me.role === 'ADMIN' ? 'Quản trị viên' : 'Học viên'}</div>
            </div>
          </div>
          <Link to="/profile" role="menuitem" className={menuItem} onClick={() => setOpen(false)}>
            Hồ sơ của tôi
          </Link>
          <button
            type="button"
            role="menuitem"
            className={menuItem}
            onClick={() => {
              setOpen(false)
              logout()
            }}
          >
            Đăng xuất
          </button>
        </div>
      )}
    </div>
  )
}

export default function App() {
  const { me } = useAuth()
  const [crumb, setCrumb] = useState<string | null>(null)
  return (
    <CrumbContext.Provider value={setCrumb}>
      <div className="flex min-h-screen flex-col">
        <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/80 backdrop-blur dark:border-slate-800 dark:bg-slate-900/80">
          <div className="mx-auto flex h-14 max-w-7xl items-center gap-3 px-4 sm:px-6">
            <NavLink to="/" className="flex min-w-0 items-center gap-2 font-semibold text-slate-900 dark:text-white">
              <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-indigo-600 text-sm font-bold text-white">
                T
              </span>
              <span className="hidden truncate min-[420px]:inline">Luyện TOEIC cùng Đình nè</span>
            </NavLink>
            <nav className="ml-auto flex shrink-0 items-center gap-1">
              <NavLink to="/" end className={navClass}>
                Luyện đề
              </NavLink>
              {me?.role === 'ADMIN' && (
                <>
                  <NavLink to="/library" className={navClass}>
                    <span className="hidden sm:inline">Thư viện đề</span>
                    <span className="sm:hidden">Thư viện</span>
                  </NavLink>
                  <NavLink to="/learners" className={navClass}>
                    Học viên
                  </NavLink>
                </>
              )}
              <UserMenu />
            </nav>
          </div>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 sm:py-8">
          {me?.authenticated && <Breadcrumbs label={crumb} />}
          <Outlet />
        </main>

        <footer className="border-t border-slate-200 bg-white py-5 text-center text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
          © {YEAR} · Created by <span className="font-medium text-slate-700 dark:text-slate-200">Đình</span>
        </footer>
      </div>
    </CrumbContext.Provider>
  )
}
