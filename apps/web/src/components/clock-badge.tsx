import { useTranslation } from 'react-i18next'
import { Badge } from '@/components/ui/badge'
import { Progress } from '@/components/ui/progress'
import type { ClockState } from '@/lib/api'
import { urgency } from '@/lib/clock'
import { formatDate } from '@/lib/format'
import { cn } from '@/lib/utils'

export function ClockBadge({ clock }: { clock?: ClockState }) {
  const { t } = useTranslation()
  if (!clock) return <span className="text-muted-foreground">—</span>
  const u = urgency(clock)
  const text =
    u === 'paused' ? t('clock.paused')
    : u === 'overdue' ? t('clock.overdue', { n: Math.abs(clock.left) })
    : t('clock.left', { n: clock.left })
  const variant = u === 'overdue' ? 'destructive' : u === 'soon' ? 'warning' : u === 'paused' ? 'secondary' : 'outline'
  return <Badge variant={variant}>{text}</Badge>
}

export function ClockPanel({ clock }: { clock?: ClockState }) {
  const { t, i18n } = useTranslation()
  if (!clock) return <p className="text-sm text-muted-foreground">{t('web.noClock')}</p>
  const u = urgency(clock)
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="font-medium">{t(`kind.${clock.kind}`)}</div>
          <div className="text-xs text-muted-foreground">{clock.article} · {t(`clock.owner.${clock.owner}`)}</div>
        </div>
        <ClockBadge clock={clock} />
      </div>
      <Progress
        value={clock.ratio * 100}
        label={t('clock.used', { used: clock.used, limit: clock.limit })}
        indicatorClassName={cn(u === 'overdue' && 'bg-destructive', u === 'soon' && 'bg-warning', u === 'paused' && 'bg-muted-foreground')}
      />
      <div className="flex justify-between text-xs text-muted-foreground">
        <span>{t('clock.used', { used: clock.used, limit: clock.limit })}</span>
        <span>{t('clock.due', { date: formatDate(clock.due, i18n.language) })}</span>
      </div>
    </div>
  )
}
