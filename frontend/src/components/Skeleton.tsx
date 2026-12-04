import { cn } from '../cn'

/** One grey placeholder block; size and shape come from `className`. */
function Bar({ className }: { className?: string }) {
  return <div className={cn('rounded-lg bg-slate-200/80 dark:bg-slate-800', className)} />
}

/** Placeholder of the "new exam" form, laid out like the real one so nothing jumps when the books arrive. */
export function ExamFormSkeleton() {
  return (
    <div className="mt-6 animate-pulse space-y-5 motion-reduce:animate-none" role="status">
      <span className="sr-only">Đang tải bộ đề…</span>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <Bar className="h-20 rounded-xl" />
        <Bar className="h-20 rounded-xl" />
        <Bar className="h-20 rounded-xl" />
      </div>
      <div>
        <Bar className="mb-3 h-4 w-40" />
        <div className="space-y-3">
          <Bar className="h-32 rounded-xl" />
          <Bar className="h-32 rounded-xl" />
        </div>
      </div>
      <Bar className="h-12 w-full sm:w-48" />
    </div>
  )
}

/** Placeholder rows of the exam history. */
export function ExamListSkeleton() {
  return (
    <div className="mt-4 animate-pulse divide-y divide-slate-100 motion-reduce:animate-none dark:divide-slate-800" role="status">
      <span className="sr-only">Đang tải lịch sử làm bài…</span>
      {['w-3/5', 'w-2/5', 'w-1/2', 'w-3/5'].map((width, i) => (
        <div key={i} className="flex items-center gap-3 py-3">
          <div className="flex-1 space-y-2">
            <Bar className={cn('h-4', width)} />
            <Bar className="h-3 w-28" />
          </div>
          <Bar className="h-5 w-14 rounded-full" />
        </div>
      ))}
    </div>
  )
}
