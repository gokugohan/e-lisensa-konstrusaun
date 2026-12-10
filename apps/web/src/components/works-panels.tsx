import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, type ApplicationView } from '@/lib/api'
import { formatDate } from '@/lib/format'
import { useCaseRules } from '@/lib/rules'

/**
 * Works (DL 9/2022 arts. 25, 28, 30), final inspection (arts. 38-39), use licence (art. 43) and lapse (art. 30).
 * The server enforces every rule (who, when, 15 working days' notice, reasons); these cards only show the open step.
 */
function useCase<T>(id: string, fn: (v: T) => Promise<ApplicationView>, onDone?: () => void) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: (a) => {
      qc.setQueryData(['application', id], a)
      void qc.invalidateQueries({ queryKey: ['queue'] })
      void qc.invalidateQueries({ queryKey: ['mine'] })
      void qc.invalidateQueries({ queryKey: ['checklist', id] })
      onDone?.()
      toast.success(t('web.decided'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
}

/** Holder: start, stop / resume, ask for the inspection; sees the inspection date and any corrections. */
export function WorksPanel({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  const [reason, setReason] = useState('')
  const start = useCase<void>(a.id, () => api.startWorks(a.id))
  const stop = useCase<void>(a.id, () => api.stopWorks(a.id, reason), () => setReason(''))
  const resume = useCase<void>(a.id, () => api.resumeWorks(a.id))
  const inspect = useCase<void>(a.id, () => api.requestInspection(a.id))
  const w = a.works
  const date = (d?: string) => (d ? formatDate(d, i18n.language) : '')

  if (a.status === 'LICENCE_ISSUED') {
    return (
      <Card className="border-warning">
        <CardHeader>
          <CardTitle>{t('act.issued.title')}</CardTitle>
          <CardDescription>{t('act.issued.body')}</CardDescription>
        </CardHeader>
        <CardFooter><Button disabled={start.isPending} onClick={() => start.mutate()}>{t('act.startWorks')}</Button></CardFooter>
      </Card>
    )
  }

  if (a.status === 'WORKS' && w) {
    const corrections = w.inspection?.result === 'CORRECTIONS' ? w.inspection.note : undefined
    return (
      <Card className="border-warning">
        <CardHeader>
          <CardTitle>{t('act.works.title')}</CardTitle>
          <CardDescription>{t('act.works.body', { date: date(a.clock?.kind === 'WORKS_PERIOD' ? a.clock.due : undefined) || '—' })}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-3 text-sm">
          {corrections && <p className="text-destructive">{t('insp.corrections', { note: corrections })}</p>}
          {w.stoppedOn ? (
            <p className="font-medium text-destructive">{t('works.stopped', { date: date(w.stoppedOn) })}</p>
          ) : (
            <div className="grid gap-2">
              <Label htmlFor="stop-reason">{t('works.stopReason')}</Label>
              <Textarea id="stop-reason" value={reason} onChange={(e) => setReason(e.target.value)} rows={2} />
              <div><Button variant="outline" size="sm" disabled={stop.isPending} onClick={() => stop.mutate()}>{t('works.stop')}</Button></div>
            </div>
          )}
          {!w.stoppedOn && <p className="text-muted-foreground">{t('works.inspectHelp')}</p>}
          <WorksExtensionAsk a={a} />
        </CardContent>
        <CardFooter className="flex-wrap gap-2">
          {w.stoppedOn
            ? <Button disabled={resume.isPending} onClick={() => resume.mutate()}>{t('works.resume')}</Button>
            : <Button disabled={inspect.isPending} onClick={() => inspect.mutate()}>{t('act.inspect.btn')}</Button>}
        </CardFooter>
      </Card>
    )
  }

  if (a.status === 'INSPECTION_REQUESTED') {
    const i = w?.inspection
    return (
      <Card>
        <CardHeader>
          <CardTitle>{t('act.inspreq.title')}</CardTitle>
          <CardDescription>{t('act.inspreq.body')}</CardDescription>
        </CardHeader>
        <CardContent className="text-sm">
          {i?.scheduledFor
            ? <p className="font-medium">{t('insp.scheduled', { date: date(i.scheduledFor), committee: i.committee ?? '' })}</p>
            : <p className="text-muted-foreground">{t('insp.waitDate')}</p>}
        </CardContent>
      </Card>
    )
  }

  if (a.status === 'COMPLETED') {
    return (
      <Card className="border-success">
        <CardHeader>
          <CardTitle>{t('act.done.title')}</CardTitle>
          <CardDescription>{t('act.done.body')}</CardDescription>
        </CardHeader>
      </Card>
    )
  }
  return null
}

/** Technician: schedule the inspection (15 working days' notice, art. 38), then record the result (art. 39). */
export function InspectionPanel({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  const i = a.works?.inspection
  const rules = useCaseRules(a)
  const [date, setDate] = useState(i?.scheduledFor ?? '')
  const [typed, setCommittee] = useState<string>()
  // Q13: until someone types, offer the case's committee, else the standard one from the legal settings
  const committee = typed ?? (i?.committee || rules?.inspectionCommittee || '')
  const [note, setNote] = useState('')
  const schedule = useCase<void>(a.id, () => api.scheduleInspection(a.id, date, committee))
  const record = useCase<'APPROVED' | 'CORRECTIONS'>(a.id, (o) => api.recordInspection(a.id, o, note), () => setNote(''))

  return (
    <Card>
      <CardHeader>
        <CardTitle>{i?.scheduledFor ? t('insp.resultTitle') : t('insp.scheduleTitle')}</CardTitle>
        <CardDescription>{i?.scheduledFor ? t('insp.resultHelp') : t('insp.scheduleHelp')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2 text-sm">
        {i?.scheduledFor && (
          <p className="font-medium">{t('insp.scheduled', { date: formatDate(i.scheduledFor, i18n.language), committee: i.committee ?? '' })}</p>
        )}
        <div className="grid gap-2 sm:grid-cols-[auto_1fr] sm:items-end">
          <div className="grid gap-1">
            <Label htmlFor="insp-date">{t('insp.date')}</Label>
            <Input id="insp-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          </div>
          <div className="grid gap-1">
            <Label htmlFor="insp-committee">{t('insp.committee')}</Label>
            <Input id="insp-committee" value={committee} onChange={(e) => setCommittee(e.target.value)} />
          </div>
        </div>
        <div>
          <Button variant="outline" size="sm" disabled={schedule.isPending || !date || !committee.trim()} onClick={() => schedule.mutate()}>
            {t('insp.schedule')}
          </Button>
        </div>
        {i?.scheduledFor && (
          <div className="grid gap-2 border-t pt-3">
            <Label htmlFor="insp-note">{t('rev.reason')}</Label>
            <Textarea id="insp-note" value={note} onChange={(e) => setNote(e.target.value)} rows={2} />
          </div>
        )}
      </CardContent>
      {i?.scheduledFor && (
        <CardFooter className="flex-wrap justify-end gap-2">
          <Button variant="outline" disabled={record.isPending}
            onClick={() => (note.trim() ? record.mutate('CORRECTIONS') : toast.error(t('rev.reason.need')))}>
            {t('insp.askCorrections')}
          </Button>
          <Button disabled={record.isPending} onClick={() => record.mutate('APPROVED')}>{t('insp.approve')}</Button>
        </CardFooter>
      )}
    </Card>
  )
}

/** Technician: issue the use licence after an approved inspection (art. 43). */
export function UseLicencePanel({ a }: { a: ApplicationView }) {
  const { t } = useTranslation()
  const issue = useCase<void>(a.id, () => api.issueUseLicence(a.id))
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('ul.title')}</CardTitle>
        <CardDescription>{t('ul.help')}</CardDescription>
      </CardHeader>
      <CardFooter><Button disabled={issue.isPending} onClick={() => issue.mutate()}>{t('ul.btn')}</Button></CardFooter>
    </Card>
  )
}

/**
 * Declare the licence lapsed, only when the server reports a ground (art. 30), with reasons. The technician or the
 * Director-General, as the case's legal settings say (question 12).
 */
export function LapsePanel({ a, director = false }: { a: ApplicationView; director?: boolean }) {
  const { t } = useTranslation()
  const rules = useCaseRules(a)
  const [note, setNote] = useState('')
  const lapse = useCase<void>(a.id, () => api.declareLapse(a.id, note, director), () => setNote(''))
  if (!a.works?.lapseGround || !rules || (rules.lapseDeclaredBy === 'DIRECTOR') !== director) return null
  return (
    <Card className="border-destructive">
      <CardHeader>
        <CardTitle>{t('lapse.title')}</CardTitle>
        <CardDescription>{t('lapse.help')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2">
        <Label htmlFor="lapse-note">{t('rev.reason')}</Label>
        <Textarea id="lapse-note" value={note} onChange={(e) => setNote(e.target.value)} rows={2} />
      </CardContent>
      <CardFooter className="justify-end">
        <Button variant="destructive" disabled={lapse.isPending}
          onClick={() => (note.trim() ? lapse.mutate() : toast.error(t('rev.reason.need')))}>
          {t('lapse.btn')}
        </Button>
      </CardFooter>
    </Card>
  )
}

/** Holder, art. 30: ask once for more time to finish the works (at most half the works period). */
function WorksExtensionAsk({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  const [reason, setReason] = useState('')
  const ask = useCase<void>(a.id, () => api.requestWorksExtension(a.id, reason), () => setReason(''))
  const x = a.works?.extension
  return (
    <div className="grid gap-2 border-t pt-3">
      <div className="font-medium">{t('wext.title')}</div>
      {!x && (
        <>
          <p className="text-xs text-muted-foreground">{t('wext.help')}</p>
          <Label htmlFor="wext-reason">{t('ext.reason')}</Label>
          <Textarea id="wext-reason" rows={2} value={reason} onChange={(e) => setReason(e.target.value)} />
          <div><Button variant="outline" size="sm" disabled={ask.isPending || !reason.trim()} onClick={() => ask.mutate()}>{t('ext.ask')}</Button></div>
        </>
      )}
      {x && !x.decidedOn && <p>{t('ext.pending', { date: formatDate(x.requestedOn, i18n.language) })}</p>}
      {x?.decidedOn && <p>{x.granted ? t('ext.granted', { n: x.grantedMonths }) : t('ext.refused')}{x.note ? ` ${x.note}` : ''}</p>}
    </div>
  )
}

/** Officer or Director-General (question 15), art. 30: grant up to half the works period, or refuse with reasons. */
export function WorksExtensionDecisionPanel({ a, director = false }: { a: ApplicationView; director?: boolean }) {
  const { t, i18n } = useTranslation()
  const rules = useCaseRules(a)
  const max = Math.max(1, Math.floor((a.works?.worksMonths ?? 2) / 2))
  const [months, setMonths] = useState(max)
  const [note, setNote] = useState('')
  const decide = useCase<boolean>(a.id, (grant) => api.decideWorksExtension(a.id, grant, grant ? months : null, note, director), () => setNote(''))
  const x = a.works?.extension
  if (!x || x.decidedOn || !rules || (rules.worksExtensionGrantedBy === 'DIRECTOR') !== director) return null
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('wext.decideTitle')}</CardTitle>
        <CardDescription>{t('ext.pending', { date: formatDate(x.requestedOn, i18n.language) })}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2">
        <p className="text-sm">{x.reason}</p>
        <Label htmlFor="wext-months">{t('wext.months', { n: max })}</Label>
        <Input id="wext-months" type="number" min={1} max={max} inputMode="numeric" className="max-w-24"
          value={months} onChange={(e) => setMonths(Number(e.target.value))} />
        <Label htmlFor="wext-note">{t('web.note')}</Label>
        <Textarea id="wext-note" rows={2} value={note} onChange={(e) => setNote(e.target.value)} />
      </CardContent>
      <CardFooter className="justify-end gap-2">
        <Button variant="outline" disabled={decide.isPending}
          onClick={() => (note.trim() ? decide.mutate(false) : toast.error(t('rev.reason.need')))}>{t('rev.refuse')}</Button>
        <Button disabled={decide.isPending} onClick={() => decide.mutate(true)}>{t('ext.grant')}</Button>
      </CardFooter>
    </Card>
  )
}
