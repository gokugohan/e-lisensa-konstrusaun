import { useQuery } from '@tanstack/react-query'
import {
  AlarmClock, AlertOctagon, ArrowRight, CalendarClock, CheckCircle2, FileSignature, Gavel, Hourglass, Inbox, Scale,
  ShieldAlert,
} from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { STAGE_OF, STAGES } from '@/components/case-stepper'
import { BarList, SegmentBar, type Part } from '@/components/charts'
import { Kpi } from '@/components/kpi'
import { PageHeader } from '@/components/page-header'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { api, type QueueItem } from '@/lib/api'
import { urgency } from '@/lib/clock'
import { formatDate } from '@/lib/format'
import { useNoticeText, useNotifications } from '@/lib/notifications'
import { withCache } from '@/lib/offline-cache'
import { useSession } from '@/lib/session'
import { useCaseLink } from '@/pages/notifications-page'

/**
 * The start page of MOP staff (ADR 0027): headline numbers, cases by stage, the legal deadlines, enforcement and recent
 * activity, each drawn only from lists the person's role can already read (the server decides what that is).
 */
function Panel({ title, description, action, children, className }: { title: string; description?: string; action?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <Card className={className}>
      <CardHeader className="flex flex-wrap items-start justify-between gap-2">
        <div className="grid gap-1.5">
          <CardTitle className="text-base">{title}</CardTitle>
          {description && <CardDescription>{description}</CardDescription>}
        </div>
        {action}
      </CardHeader>
      <CardContent>{children}</CardContent>
    </Card>
  )
}

export function DashboardPage() {
  const { t, i18n } = useTranslation()
  const { me, isTechnician, isDirector, isHeadOfService } = useSession()
  const enforcementStaff = isTechnician || isDirector || isHeadOfService
  const queue = useQuery({ queryKey: ['queue'], queryFn: api.queue, enabled: isTechnician, refetchInterval: 60_000 })
  const toSign = useQuery({ queryKey: ['director-queue'], queryFn: () => api.directorQueue(), enabled: isDirector, refetchInterval: 60_000 })
  const enf = useQuery({ queryKey: ['enforcement-list'], queryFn: () => api.enforcementCases(), enabled: enforcementStaff, refetchInterval: 60_000 })
  const agenda = useQuery({ queryKey: ['agenda'], queryFn: () => withCache('agenda', () => api.agenda()), enabled: isTechnician, networkMode: 'always' })
  const notices = useNotifications(!!me)
  const noticeText = useNoticeText()
  const noticeLink = useCaseLink()

  const cases: QueueItem[] = isTechnician ? queue.data ?? [] : isDirector ? toSign.data ?? [] : []
  const enfCases = enf.data ?? []
  const unit = (n: number) => t('dash.cases', { n })
  const today = new Date().toISOString().slice(0, 10)
  const in14 = new Date(Date.now() + 14 * 86_400_000).toISOString().slice(0, 10)
  const inspections = (agenda.data ?? []).filter((a) => a.kind === 'INSPECTION' && a.date).sort((a, b) => a.date!.localeCompare(b.date!))
  const count = (f: (c: QueueItem) => boolean) => cases.filter(f).length
  const overdue = count((c) => !!c.clock && urgency(c.clock) === 'overdue')
  const soon = count((c) => !!c.clock && urgency(c.clock) === 'soon')
  const appealsPending = enfCases.reduce((s, c) => s + (c.appeals ?? []).filter((a) => a.outcome === 'PENDING').length, 0)

  const kpis = [
    isTechnician && <Kpi key="active" label={t('dash.kpi.active')} value={cases.length} icon={Inbox} tone="neutral" />,
    isDirector && <Kpi key="sign" label={t('dash.kpi.toSign')} value={cases.length} icon={FileSignature} tone="neutral" />,
    (isTechnician || isDirector) && <Kpi key="overdue" label={t('dash.overdue')} value={overdue} icon={AlertOctagon} tone="danger" />,
    (isTechnician || isDirector) && <Kpi key="soon" label={t('dash.soon')} value={soon} icon={AlarmClock} tone="warning" />,
    isTechnician && <Kpi key="insp" label={t('dash.kpi.inspections14')} value={inspections.filter((a) => a.date! >= today && a.date! <= in14).length} icon={CalendarClock} tone="muted" />,
    isHeadOfService && <Kpi key="confirm" label={t('dash.kpi.toConfirm')} value={enfCases.filter((c) => c.status === 'STOP_ORDERED').length} icon={ShieldAlert} tone="warning" />,
    (isHeadOfService || isDirector) && <Kpi key="decide" label={t('dash.kpi.toDecide')} value={enfCases.filter((c) => c.status === 'CONFIRMED').length} icon={Gavel} tone="neutral" />,
    isHeadOfService && <Kpi key="appeals" label={t('dash.kpi.appeals')} value={appealsPending} icon={Scale} tone="muted" />,
    isHeadOfService && <Kpi key="open" label={t('dash.kpi.openEnf')} value={enfCases.filter((c) => !['CLOSED', 'LAPSED', 'NOT_CONFIRMED'].includes(c.status)).length} icon={Inbox} tone="neutral" />,
  ].filter(Boolean).slice(0, 4)

  const stageRows = Array.from({ length: STAGES }, (_, i) => ({
    key: String(i), label: t(`case.stage.${i + 1}`), value: count((c) => STAGE_OF[c.status] === i),
  }))
  const clocks = cases.filter((c) => c.clock)
  const parts: Part[] = [
    { key: 'overdue', label: t('dash.overdue'), value: overdue, color: 'var(--destructive)', icon: AlertOctagon },
    { key: 'soon', label: t('dash.soon'), value: soon, color: 'var(--warning)', icon: AlarmClock },
    { key: 'waiting', label: t('dash.waiting'), value: clocks.filter((c) => urgency(c.clock!) === 'paused').length, color: 'var(--status-neutral)', icon: Hourglass },
    { key: 'ok', label: t('dash.ok'), value: clocks.filter((c) => urgency(c.clock!) === 'ok').length, color: 'var(--success)', icon: CheckCircle2 },
  ]
  const enfRows = (['STOP_ORDERED', 'CONFIRMED', 'DECIDED', 'CLOSED'] as const).map((s) => ({
    key: s, label: t(`enf.status.${s}`), value: enfCases.filter((c) => c.status === s).length,
  }))
  const recent = (notices.data ?? []).slice(0, 6)

  return (
    <div className="grid gap-6">
      <PageHeader title={t('nav.dashboard')} description={t('dash.lead')} />
      {kpis.length > 0 && <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">{kpis}</div>}

      <div className="grid gap-6 xl:grid-cols-12">
        {(isTechnician || isDirector) && (
          <Panel className="xl:col-span-7" title={t('dash.byStage')} description={t('dash.byStageHelp')}
            action={isTechnician && <Link to="/officer" className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline">{t('dash.allNotices')}<ArrowRight className="size-4" aria-hidden /></Link>}>
            <BarList rows={stageRows} caption={t('dash.byStage')} unit={unit} />
          </Panel>
        )}
        {(isTechnician || isDirector) && (
          <Panel className="xl:col-span-5" title={t('dash.deadlines')} description={t('dash.deadlinesHelp')}>
            <SegmentBar parts={parts} caption={t('dash.deadlines')} unit={unit} />
          </Panel>
        )}
        {enforcementStaff && (
          <Panel className="xl:col-span-5" title={t('dash.enforcement')} description={t('dash.enforcementHelp')}
            action={<Link to="/enforcement" className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline">{t('dash.allNotices')}<ArrowRight className="size-4" aria-hidden /></Link>}>
            <BarList rows={enfRows} caption={t('dash.enforcement')} unit={unit} />
          </Panel>
        )}
        <Panel className={enforcementStaff ? 'xl:col-span-7' : 'xl:col-span-12'} title={t('dash.activity')}
          action={<Link to="/notifications" className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline">{t('dash.allNotices')}<ArrowRight className="size-4" aria-hidden /></Link>}>
          {recent.length === 0 ? <p className="text-sm text-muted-foreground">{t('dash.noActivity')}</p> : (
            <ul className="divide-y">
              {recent.map((n) => {
                const to = noticeLink(n)
                const body = (
                  <>
                    <span className={`mt-1.5 size-2 shrink-0 rounded-full ${n.read ? 'bg-border' : 'bg-primary'}`} aria-hidden />
                    <span className="min-w-0 flex-1 text-sm">{noticeText(n)}</span>
                    <span className="shrink-0 text-xs text-muted-foreground">{formatDate(n.createdAt, i18n.language)}</span>
                  </>
                )
                return (
                  <li key={n.id}>
                    {to ? <Link to={to} className="flex gap-3 rounded-md px-1 py-3 hover:bg-muted/50">{body}</Link> : <div className="flex gap-3 px-1 py-3">{body}</div>}
                  </li>
                )
              })}
            </ul>
          )}
        </Panel>
        {isTechnician && (
          <Panel className="xl:col-span-12" title={t('dash.upcoming')}
            action={<Link to="/inspector" className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline">{t('dash.allNotices')}<ArrowRight className="size-4" aria-hidden /></Link>}>
            {inspections.length === 0 ? <p className="text-sm text-muted-foreground">{t('dash.noUpcoming')}</p> : (
              <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
                {inspections.slice(0, 6).map((a) => (
                  <li key={a.applicationId}>
                    <Link to={`/officer/applications/${a.applicationId}`} className="flex items-center gap-3 rounded-xl border p-3 transition-colors hover:bg-muted/50">
                      <span className="grid size-11 shrink-0 place-items-center rounded-lg bg-primary/10 text-center text-primary">
                        <CalendarClock className="size-5" aria-hidden />
                      </span>
                      <span className="grid min-w-0 leading-tight">
                        <span className="font-medium">{a.reference}</span>
                        <span className="truncate text-xs text-muted-foreground">{a.parcelCadastralId} · {formatDate(a.date!, i18n.language)}</span>
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </Panel>
        )}
      </div>
    </div>
  )
}
