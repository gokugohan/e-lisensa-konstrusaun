import { cn } from '@/lib/utils'

/** Simple determinate progress bar; value 0–100. */
export function Progress({ value, className, indicatorClassName, label }: { value: number; className?: string; indicatorClassName?: string; label?: string }) {
  const v = Math.max(0, Math.min(100, value))
  return (
    <div role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(v)} aria-label={label} className={cn('relative h-2 w-full overflow-hidden rounded-full bg-primary/20', className)}>
      <div className={cn('h-full bg-primary transition-all', indicatorClassName)} style={{ width: `${v}%` }} />
    </div>
  )
}
