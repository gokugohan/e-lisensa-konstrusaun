import { useQuery } from '@tanstack/react-query'
import { AlarmClock, AlertOctagon, Hourglass, Inbox, Search } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ClockBadge } from '@/components/clock-badge'
import { PageHeader } from '@/components/page-header'
import { urgency } from '@/lib/clock'
import { Badge } from '@/components/ui/badge'
import { Card } from '@/components/ui/card'
import { Kpi } from '@/components/kpi'
import { Input } from '@/components/ui/input'
import { Table, TableBody, TableCell, TableHeader, TableRow } from '@/components/ui/table'
import { Th } from '@/components/list-toolbar'
import { api, type QueueItem } from '@/lib/api'
import { cn } from '@/lib/utils'

type Filter = 'mine' | 'applicant' | 'all'
// An overdue applicant clock (late start, works stopped too long, art. 30) needs MOP, so it is not "waiting".
const waiting = (q: QueueItem) => (q.clock?.owner === 'APPLICANT' && !q.clock.overdue) || q.status === 'WAITING_APPLICANT'

export function QueuePage() {
  const { t } = useTranslation()
  const [filter, setFilter] = useState<Filter>('mine')
  const [search, setSearch] = useState('')
  // Polling replaces push: officers need minutes-fresh, not seconds-fresh (ADR 0005).
  const q = useQuery({ queryKey: ['queue'], queryFn: api.queue, refetchInterval: 60_000 })
  const items = q.data ?? []
  const needle = search.trim().toLowerCase()
  const shown = items
    .filter((i) => (filter === 'all' ? true : filter === 'applicant' ? waiting(i) : !waiting(i)))
    .filter((i) => !needle || [i.reference, i.applicantName, i.parcelCadastralId].some((v) => v?.toLowerCase().includes(needle)))

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.queue')} description={t('queue.lead')} />
      <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Kpi label={t('queue.stat.active')} value={items.length} icon={Inbox} tone="neutral" />
        <Kpi label={t('queue.stat.due5')} value={items.filter((i) => i.clock && urgency(i.clock) === 'soon').length} icon={AlarmClock} tone="warning" />
        <Kpi label={t('queue.stat.overdue')} value={items.filter((i) => i.clock && urgency(i.clock) === 'overdue').length} icon={AlertOctagon} tone="danger" />
        <Kpi label={t('queue.stat.waiting')} value={items.filter(waiting).length} icon={Hourglass} tone="muted" />
      </div>

      <Card className="gap-0 overflow-hidden py-0">
        <div className="flex flex-wrap items-center gap-3 border-b p-3">
          <div className="inline-flex rounded-lg bg-muted p-1" role="group" aria-label={t('queue.filter')}>
            {(['mine', 'applicant', 'all'] as const).map((f) => (
              <button key={f} type="button" aria-pressed={filter === f} onClick={() => setFilter(f)}
                className={cn('rounded-md px-3 py-1.5 text-sm font-medium transition-colors',
                  filter === f ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground')}>
                {t(`queue.f.${f}`)}
              </button>
            ))}
          </div>
          <div className="relative ml-auto w-full sm:w-72">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden />
            <Input type="search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder={t('queue.search')}
              aria-label={t('queue.search')} className="pl-9" />
          </div>
        </div>
        {q.isPending ? (
          <p className="p-6 text-sm text-muted-foreground">{t('web.loading')}</p>
        ) : q.isError ? (
          <p className="p-6 text-sm text-destructive">{t('err.network')}</p>
        ) : shown.length === 0 ? (
          <div className="grid place-items-center gap-2 px-6 py-14 text-center">
            <Inbox className="size-8 text-muted-foreground/60" aria-hidden />
            <p className="text-sm text-muted-foreground">{t(needle ? 'queue.noMatch' : 'web.empty')}</p>
          </div>
        ) : (
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow className="hover:bg-transparent">
                {['col.id', 'col.applicant', 'col.parcel', 'col.work', 'col.status', 'col.clock'].map((k) => <Th key={k}>{t(k)}</Th>)}
              </TableRow>
            </TableHeader>
            <TableBody>
              {shown.map((i) => (
                <TableRow key={i.id}>
                  <TableCell className="px-4 py-3 font-medium">
                    <Link className="text-primary underline-offset-4 hover:underline" to={`/officer/applications/${i.id}`}>{i.reference}</Link>
                  </TableCell>
                  <TableCell className="px-4 py-3">{i.applicantName}</TableCell>
                  <TableCell className="px-4 py-3 font-mono text-xs">{i.parcelCadastralId}</TableCell>
                  <TableCell className="px-4 py-3 text-muted-foreground">{t(`work.${i.workType}`)} · {i.floors} · {i.grossAreaM2} m²</TableCell>
                  <TableCell className="px-4 py-3"><Badge variant="outline">{t(`status.${i.status}`)}</Badge></TableCell>
                  <TableCell className="px-4 py-3"><ClockBadge clock={i.clock} /></TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
        <div className="border-t px-4 py-2.5 text-xs text-muted-foreground">{t('queue.count', { n: shown.length, total: items.length })}</div>
      </Card>
    </div>
  )
}
