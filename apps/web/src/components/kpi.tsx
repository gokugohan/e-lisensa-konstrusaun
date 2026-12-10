import type { LucideIcon } from 'lucide-react'
import { Card } from '@/components/ui/card'
import { cn } from '@/lib/utils'

/** One headline number with its meaning (colour is never the only signal: each tile has a label and an icon). */
export function Kpi({ label, value, icon: Icon, tone }: { label: string; value: number; icon: LucideIcon; tone: 'neutral' | 'warning' | 'danger' | 'muted' }) {
  return (
    <Card className="gap-0 py-0">
      <div className="flex items-center gap-4 p-4">
        <span className={cn('grid size-10 shrink-0 place-items-center rounded-lg',
          tone === 'danger' ? 'bg-destructive/10 text-destructive' : tone === 'warning' ? 'bg-warning/20 text-warning-strong'
            : tone === 'muted' ? 'bg-muted text-muted-foreground' : 'bg-primary/10 text-primary')}>
          <Icon className="size-5" aria-hidden />
        </span>
        <div className="grid min-w-0">
          <span className="truncate text-xs font-medium text-muted-foreground">{label}</span>
          <span className={cn('text-2xl font-semibold tabular-nums leading-tight',
            tone === 'danger' && value > 0 && 'text-destructive', tone === 'warning' && value > 0 && 'text-warning-strong')}>{value}</span>
        </div>
      </div>
    </Card>
  )
}
