import { Check } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import type { Status } from '@/lib/api'
import { cn } from '@/lib/utils'

/** The licensing procedure in six stages (DL 9/2022): where a case stands, at a glance. */
export const STAGE_OF: Partial<Record<Status, number>> = {
  DRAFT: 0,
  SUBMITTED: 1, WAITING_APPLICANT: 1, CONSULTATIONS: 1, // completeness and opinions (arts. 13-15)
  PRELIM_APPROVED: 2, TECH_REVIEW: 2,                   // designs and decision (arts. 16-20)
  LICENCE_APPROVED: 3,                                  // fees and licence (arts. 24-26)
  LICENCE_ISSUED: 4, WORKS: 4, INSPECTION_REQUESTED: 4, EMBARGOED: 4, // works and final inspection (arts. 25-39)
  INSPECTION_APPROVED: 5, COMPLETED: 5,                 // use licence (art. 43)
}
export const STAGES = 6

export function CaseStepper({ status }: { status: Status }) {
  const { t } = useTranslation()
  const current = STAGE_OF[status]
  if (current === undefined) return null // refused, lapsed or archived: the status badge says it
  const done = (i: number) => i < current || status === 'COMPLETED'
  return (
    <div className="rounded-xl border bg-card px-5 py-4 shadow-sm">
      <div className="mb-3 flex items-center justify-between text-xs text-muted-foreground md:hidden">
        <span>{t('case.stepOf', { n: current + 1, total: STAGES })}</span>
        <span className="font-medium text-foreground">{t(`case.stage.${current + 1}`)}</span>
      </div>
      <ol aria-label={t('case.procedure')} className="grid grid-cols-6 gap-2">
        {Array.from({ length: STAGES }, (_, i) => (
          <li key={i} aria-current={i === current && status !== 'COMPLETED' ? 'step' : undefined} className="grid gap-2">
            <div className="flex items-center gap-2">
              <span className={cn(
                'grid size-7 shrink-0 place-items-center rounded-full border-2 text-xs font-semibold',
                done(i) ? 'border-primary bg-primary text-primary-foreground'
                  : i === current ? 'border-primary bg-background text-primary ring-4 ring-primary/15'
                    : 'border-border bg-background text-muted-foreground',
              )}>
                {done(i) ? <Check className="size-3.5" aria-hidden /> : i + 1}
              </span>
              {i < STAGES - 1 && <span className={cn('h-0.5 flex-1 rounded', done(i) ? 'bg-primary' : 'bg-border')} aria-hidden />}
            </div>
            <span className={cn('hidden text-xs leading-snug md:block', i === current ? 'font-semibold text-foreground' : 'text-muted-foreground')}>
              {t(`case.stage.${i + 1}`)}
            </span>
          </li>
        ))}
      </ol>
    </div>
  )
}
