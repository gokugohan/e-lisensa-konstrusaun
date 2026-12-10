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
 * Second stage of the licence (DL 9/2022 arts. 16-22). The server enforces who may do what and when;
 * these cards only show the step that is open and send the request.
 */
function useCaseMutation<T>(id: string, fn: (v: T) => Promise<ApplicationView>, onDone?: () => void) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: (a) => {
      qc.setQueryData(['application', id], a)
      void qc.invalidateQueries({ queryKey: ['queue'] })
      void qc.invalidateQueries({ queryKey: ['director-queue'] })
      onDone?.()
      toast.success(t('web.decided'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
}

/** Applicant, art. 16(1): send the technical designs, or ask once for more time. */
export function ApplicantTechPanel({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  const [reason, setReason] = useState('')
  const send = useCaseMutation<void>(a.id, () => api.technicalDesigns(a.id))
  const ask = useCaseMutation<void>(a.id, () => api.requestExtension(a.id, reason), () => setReason(''))
  const ext = a.extension

  return (
    <Card className="border-warning">
      <CardHeader>
        <CardTitle>{t('act.tech.title')}</CardTitle>
        <CardDescription>{t('act.tech.body')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3">
        <div className="border-t pt-3">
          <div className="text-sm font-medium">{t('ext.title')}</div>
          {!ext && (
            <div className="mt-2 grid gap-2">
              <p className="text-xs text-muted-foreground">{t('ext.help')}</p>
              <Label htmlFor="ext-reason">{t('ext.reason')}</Label>
              <Textarea id="ext-reason" value={reason} onChange={(e) => setReason(e.target.value)} rows={2} />
              <div>
                <Button variant="outline" disabled={ask.isPending || !reason.trim()} onClick={() => ask.mutate()}>{t('ext.ask')}</Button>
              </div>
            </div>
          )}
          {ext && !ext.decidedOn && <p className="mt-1 text-sm">{t('ext.pending', { date: formatDate(ext.requestedOn, i18n.language) })}</p>}
          {ext?.decidedOn && (
            <p className="mt-1 text-sm">
              {ext.granted ? t('ext.granted', { n: ext.grantedMonths }) : t('ext.refused')}
              {ext.note ? ` ${ext.note}` : ''}
            </p>
          )}
        </div>
      </CardContent>
      <CardFooter>
        <Button disabled={send.isPending} onClick={() => send.mutate()}>{t('act.tech.send')}</Button>
      </CardFooter>
    </Card>
  )
}

/**
 * Art. 16(1): grant (with the months to add) or refuse (with reasons) the one extension. The technician or the
 * Director-General decides, as the case's legal settings say (question 5).
 */
export function ExtensionDecisionPanel({ a, director = false }: { a: ApplicationView; director?: boolean }) {
  const { t, i18n } = useTranslation()
  const rules = useCaseRules(a)
  const [months, setMonths] = useState(3)
  const [note, setNote] = useState('')
  const decide = useCaseMutation<boolean>(a.id, (grant) => api.decideExtension(a.id, grant, grant ? months : null, note, director))
  const ext = a.extension
  if (!ext || ext.decidedOn || !rules) return null
  if ((rules.extensionGrantedBy === 'DIRECTOR') !== director) return null

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('ext.decideTitle')}</CardTitle>
        <CardDescription>{t('ext.pending', { date: formatDate(ext.requestedOn, i18n.language) })}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2">
        <p className="text-sm">{ext.reason}</p>
        <Label htmlFor="ext-months">{t('ext.months')}</Label>
        <Input id="ext-months" type="number" min={1} max={rules.extensionMaxMonths} inputMode="numeric" value={months} onChange={(e) => setMonths(Number(e.target.value))} className="max-w-24" />
        <Label htmlFor="ext-note">{t('web.note')}</Label>
        <Textarea id="ext-note" value={note} onChange={(e) => setNote(e.target.value)} rows={2} />
      </CardContent>
      <CardFooter className="justify-end">
        <Button variant="outline" disabled={decide.isPending} onClick={() => (note.trim() ? decide.mutate(false) : toast.error(t('rev.reason.need')))}>
          {t('rev.refuse')}
        </Button>
        <Button disabled={decide.isPending} onClick={() => decide.mutate(true)}>{t('ext.grant')}</Button>
      </CardFooter>
    </Card>
  )
}

/** Decision card shared by the technician's proposal and the Director-General's decision (art. 20). */
function DecisionCard({ a, title, help, approveLabel, refuseLabel, send, withMonths = false }: {
  a: ApplicationView
  title: string
  help: string
  approveLabel: string
  refuseLabel: string
  send: (outcome: 'APPROVE' | 'REFUSE', note: string, worksMonths?: number) => Promise<ApplicationView>
  /** Technician's proposal: the works period (art. 25), prefilled with what the applicant stated. */
  withMonths?: boolean
}) {
  const { t } = useTranslation()
  const [note, setNote] = useState('')
  const [months, setMonths] = useState(a.works?.worksMonths ?? 12)
  const decide = useCaseMutation<'APPROVE' | 'REFUSE'>(a.id, (o) => send(o, note, withMonths ? months : undefined), () => setNote(''))
  return (
    <Card>
      <CardHeader>
        <CardTitle>{title}</CardTitle>
        <CardDescription>{help}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2">
        <Label htmlFor={`dec-${a.id}`}>{t('rev.conditions')} / {t('rev.reason')}</Label>
        <Textarea id={`dec-${a.id}`} value={note} onChange={(e) => setNote(e.target.value)} rows={3} />
        {withMonths && (
          <>
            <Label htmlFor={`months-${a.id}`}>{t('f.worksMonths')}</Label>
            <Input id={`months-${a.id}`} type="number" min={1} max={120} inputMode="numeric" className="max-w-24"
              value={months} onChange={(e) => setMonths(Number(e.target.value))} />
          </>
        )}
      </CardContent>
      <CardFooter className="flex-wrap justify-end gap-2">
        <Button variant="outline" disabled={decide.isPending} onClick={() => (note.trim() ? decide.mutate('REFUSE') : toast.error(t('rev.reason.need')))}>
          {refuseLabel}
        </Button>
        <Button disabled={decide.isPending} onClick={() => decide.mutate('APPROVE')}>{approveLabel}</Button>
      </CardFooter>
    </Card>
  )
}

const proposed = (a: ApplicationView) => a.timeline.some((e) => e.eventKey.startsWith('ev.licenceProposed.'))

/** Technician: review the technical designs and propose to the Director-General. */
export function ProposalPanel({ a }: { a: ApplicationView }) {
  const { t } = useTranslation()
  if (proposed(a)) return <p className="text-sm text-muted-foreground">{t('proposal.waiting')}</p>
  return (
    <DecisionCard a={a} title={t('proposal.title')} help={t('proposal.help')}
      approveLabel={t('proposal.approve')} refuseLabel={t('proposal.refuse')} withMonths
      send={(o, note, months) => api.proposeLicence(a.id, o, note, months)} />
  )
}

/** Director-General, art. 20: the final decision, after the technician's proposal. */
export function DirectorDecisionPanel({ a }: { a: ApplicationView }) {
  const { t } = useTranslation()
  if (!proposed(a)) return null
  return (
    <DecisionCard a={a} title={t('director.title')} help={t('director.help')}
      approveLabel={t('rev.approveLicence')} refuseLabel={t('rev.refuse')}
      send={(o, note) => api.decideLicence(a.id, o, note)} />
  )
}
