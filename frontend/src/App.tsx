import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from './auth'
import { cn } from './cn'

const YEAR = new Date().getFullYear()

const navClass = ({ isActive }: { isActive: boolean }) =>
  cn(
    'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
    isActive
      ? 'bg-indigo-50 text-indigo-700 dark:bg-indigo-950 dark:text-indigo-300'
      : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white',
  )

export default function App() {
  const { me, logout } = useAuth()
  return (
    <div className="flex min-h-screen flex-col">
      <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/80 backdrop-blur dark:border-slate-800 dark:bg-slate-900/80">
        <div className="mx-auto flex h-14 max-w-7xl items-center gap-3 px-4 sm:px-6">
          <NavLink to="/" className="flex min-w-0 items-center gap-2 font-semibold text-slate-900 dark:text-white">
            <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-indigo-600 text-sm font-bold text-white">
              T
            </span>
            <span className="truncate">Luyện TOEIC cùng Đình nè</span>
          </NavLink>
          <nav className="ml-auto flex shrink-0 gap-1">
            <NavLink to="/" end className={navClass}>
              Luyện đề
            </NavLink>
            {me?.role === 'ADMIN' && (
              <NavLink to="/library" className={navClass}>
                <span className="hidden sm:inline">Thư viện đề</span>
                <span className="sm:hidden">Thư viện</span>
              </NavLink>
            )}
            {me?.authenticated && (
              <button
                onClick={logout}
                title={`Đăng xuất (${me.username})`}
                className="cursor-pointer rounded-lg px-2 py-2 text-sm font-medium text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-900 sm:px-3 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white"
              >
                <span className="hidden sm:inline">Đăng xuất</span>
                <span className="sm:hidden" aria-label="Đăng xuất">
                  ⎋
                </span>
              </button>
            )}
          </nav>
        </div>
      </header>

      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 sm:py-8">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white py-5 text-center text-sm text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
        © {YEAR} · Created by <span className="font-medium text-slate-700 dark:text-slate-200">Đình</span>
      </footer>
    </div>
  )
}
