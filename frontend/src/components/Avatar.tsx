import { avatarEmoji } from '../avatars'
import { cn } from '../cn'

const SIZE = {
  sm: 'size-8 text-lg',
  md: 'size-10 text-xl',
  lg: 'size-16 text-4xl',
}

/** The account's animal icon in a round badge. */
export default function Avatar({ avatar, size = 'sm', className }: { avatar: string | null; size?: keyof typeof SIZE; className?: string }) {
  return (
    <span
      aria-hidden="true"
      className={cn(
        'grid shrink-0 place-items-center rounded-full bg-amber-50 ring-1 ring-amber-200 select-none dark:bg-amber-950/60 dark:ring-amber-900',
        SIZE[size],
        className,
      )}
    >
      {avatarEmoji(avatar)}
    </span>
  )
}
