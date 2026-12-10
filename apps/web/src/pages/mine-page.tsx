import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ClockBadge } from '@/components/clock-badge'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { api, ApiError, type QueueItem } from '@/lib/api'
import { PageHeader } from '@/components/page-header'

/**
 * Finished: nothing more to do (use licence granted, refused or lapsed; DL 9/2022 arts. 20, 22, 30, 43).
 * An issued licence is not finished: the applicant must start works within 90 days (art. 30).
 */
const DONE = new Set(['COMPLETED', 'REFUSED', 'LAPSED', 'ARCHIVED'])
/** The applicant must act: a draft, or a clock the applicant owns (corrections, designs, fees). */
const needsYou = (i: QueueItem) => i.status === 'DRAFT' || i.clock?.owner === 'APPLICANT'

/** The applicant's own applications, grouped by who must act (the server returns only the caller's own). */
export function MinePage() {
  const { t } = useTranslation()
  const q = useQuery({ queryKey: ['mine'], queryFn: () => api.mine() })

  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>

  const items = q.data
  const groups: [string, QueueItem[]][] = [
    ['mine.needsYou', items.filter((i) => !DONE.has(i.status) && needsYou(i))],
    ['mine.withMop', items.filter((i) => !DONE.has(i.status) && !needsYou(i))],
    ['mine.done', items.filter((i) => DONE.has(i.status))],
  ]

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.mine')} description={t('mine.lead')}
        actions={<Button asChild><Link to="/apply">{t('mine.new')}</Link></Button>} />
      {items.length === 0 && <p className="text-sm text-muted-foreground">{t('web.empty')}</p>}
      {groups.filter(([, list]) => list.length > 0).map(([key, list]) => (
        <section key={key} className="grid gap-3">
          <h2 className="text-sm font-semibold text-muted-foreground">{t(key)}</h2>
          {list.map((i) => (
            <Card key={i.id} className="py-4">
              <CardContent className="flex flex-wrap items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link className="font-medium underline-offset-4 hover:underline" to={`/applications/${i.id}`}>{i.reference}</Link>
                    <Badge variant="outline">{t(`status.${i.status}`)}</Badge>
                  </div>
                  <div className="text-sm text-muted-foreground">
                    {i.parcelCadastralId} · {t(`work.${i.workType}`)} · {i.floors} · {i.grossAreaM2} m²
                  </div>
                </div>
                {i.clock && <ClockBadge clock={i.clock} />}
              </CardContent>
            </Card>
          ))}
        </section>
      ))}
    </div>
  )
}
