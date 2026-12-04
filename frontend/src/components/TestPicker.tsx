import type { BookView } from '../api'
import { cn } from '../cn'

interface Props {
  /** Only books and tests that can be practised. */
  books: BookView[]
  selected: number[]
  onChange: (testIds: number[]) => void
  /** Pick exactly one test instead of any number of them. */
  single?: boolean
}

/** The tests of every book as small buttons, e.g. to mix Test 1 of one book with Test 4 of another. */
export default function TestPicker({ books, selected, onChange, single }: Props) {
  const toggle = (id: number) => {
    if (single) onChange([id])
    else onChange(selected.includes(id) ? selected.filter((x) => x !== id) : [...selected, id])
  }
  return (
    <div className="space-y-3">
      {books.map((b) => {
        const ids = b.tests.map((t) => t.id)
        const all = ids.every((id) => selected.includes(id))
        return (
          <div key={b.id} role="group" aria-label={b.name} className="rounded-xl border border-slate-200 p-3 dark:border-slate-700">
            <div className="mb-2 flex items-center justify-between gap-3">
              <span className="min-w-0 truncate text-sm font-medium">{b.name}</span>
              {!single && (
                <button
                  type="button"
                  className="btn-link shrink-0 text-xs"
                  aria-label={`${all ? 'Bỏ chọn' : 'Chọn cả bộ'} ${b.name}`}
                  onClick={() => onChange([...selected.filter((id) => !ids.includes(id)), ...(all ? [] : ids)])}
                >
                  {all ? 'Bỏ chọn' : 'Chọn cả bộ'}
                </button>
              )}
            </div>
            <div className="grid grid-cols-[repeat(auto-fill,minmax(4.5rem,1fr))] gap-2">
              {b.tests.map((t) => {
                const on = selected.includes(t.id)
                return (
                  <button
                    key={t.id}
                    type="button"
                    aria-pressed={on}
                    onClick={() => toggle(t.id)}
                    className={cn(
                      'cursor-pointer rounded-lg border px-2 py-2 text-center text-sm whitespace-nowrap transition',
                      on
                        ? 'border-indigo-600 bg-indigo-600 text-white'
                        : 'border-slate-300 hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800',
                    )}
                  >
                    Test {t.number}
                  </button>
                )
              })}
            </div>
          </div>
        )
      })}
    </div>
  )
}
