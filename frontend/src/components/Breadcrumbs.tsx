import { Link, useLocation } from 'react-router-dom'

interface Crumb {
  label: string
  to?: string
}

/** Where the page sits in the site, from the URL; `label` names the last item on detail pages. */
function crumbsFor(path: string, label: string | null): Crumb[] {
  const home = { label: 'Luyện đề', to: '/' }
  const parts = path.split('/').filter(Boolean)
  switch (parts[0]) {
    case 'exams':
      return [home, { label: label ?? 'Bài làm' }]
    case 'library':
      return parts[1] === 'tests'
        ? [home, { label: 'Thư viện đề', to: '/library' }, { label: label ?? 'Duyệt đề' }]
        : [home, { label: 'Thư viện đề' }]
    case 'learners':
      return parts[1]
        ? [home, { label: 'Học viên', to: '/learners' }, { label: label ?? 'Hồ sơ học viên' }]
        : [home, { label: 'Học viên' }]
    case 'profile':
      return [home, { label: 'Hồ sơ của tôi' }]
    default:
      return []
  }
}

export default function Breadcrumbs({ label }: { label: string | null }) {
  const crumbs = crumbsFor(useLocation().pathname, label)
  if (crumbs.length < 2) return null // the home page needs none
  return (
    <nav aria-label="Breadcrumb" className="mb-4 sm:mb-5">
      <ol className="flex min-w-0 flex-wrap items-center gap-x-1.5 gap-y-1 text-sm text-slate-500 dark:text-slate-400">
        {crumbs.map((c, i) => {
          const last = i === crumbs.length - 1
          return (
            <li key={i} className="flex min-w-0 items-center gap-1.5">
              {i > 0 && (
                <span aria-hidden="true" className="text-slate-300 dark:text-slate-600">
                  /
                </span>
              )}
              {last || !c.to ? (
                <span
                  aria-current={last ? 'page' : undefined}
                  className="max-w-[60vw] truncate font-medium text-slate-800 sm:max-w-md dark:text-slate-200"
                >
                  {c.label}
                </span>
              ) : (
                <Link to={c.to} className="hover:text-indigo-600 hover:underline dark:hover:text-indigo-400">
                  {c.label}
                </Link>
              )}
            </li>
          )
        })}
      </ol>
    </nav>
  )
}
