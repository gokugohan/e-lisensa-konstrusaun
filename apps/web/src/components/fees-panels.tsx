import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, type ApplicationView } from '@/lib/api'
import { formatDate, formatUsd } from '@/lib/format'

/**
 * Fees and guarantee (DL 9/2022 arts. 21(3), 24; amounts illustrative until art. 29 is regulated), payment at the
 * bank or Treasury with MOP confirmation, licence issue (art. 26) and the documents (arts. 26, 27).
 * The server enforces every step; these cards only show the open one.
 */
const fail = (t: (k: string) => string) => (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic'))

function useInvalidate(id: string) {
  const qc = useQueryClient()
  return () => {
    void qc.invalidateQueries({ queryKey: ['fees', id] })
    void qc.invalidateQueries({ queryKey: ['application', id] })
    void qc.invalidateQueries({ queryKey: ['queue'] })
  }
}

/** The fee notice; the applicant declares payment, MOP confirms or rejects with reasons. */
export function FeesPanel({ a, officer }: { a: ApplicationView; officer: boolean }) {
  const { t, i18n } = useTranslation()
  const q = useQuery({ queryKey: ['fees', a.id], queryFn: () => api.fees(a.id) })
  const refresh = useInvalidate(a.id)
  const [note, setNote] = useState('')
  const declare = useMutation({ mutationFn: () => api.declarePaid(a.id), onSuccess: () => { refresh(); toast.success(t('web.decided')) }, onError: fail(t) })
  const decide = useMutation({
    mutationFn: (confirm: boolean) => api.decidePayment(a.id, confirm, note),
    onSuccess: () => { refresh(); setNote(''); toast.success(t('web.decided')) },
    onError: fail(t),
  })
  if (!q.data) return null
  const n = q.data
  const awaiting = !!n.declaredOn && !n.confirmedOn

  return (
    <Card className={officer ? undefined : 'border-warning'}>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-2">
          <CardTitle>{officer ? t('pay.checkTitle') : t('act.pay.title')}</CardTitle>
          {n.illustrative && <Badge variant="warning">{t('pay.illustrative')}</Badge>}
        </div>
        <CardDescription>{officer ? t('pay.checkHelp') : t('act.pay.body')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        <dl className="grid gap-1">
          {Object.entries(n.items).map(([item, amount]) => (
            <div key={item} className="flex justify-between gap-2"><dt>{t(`fee.${item}`)}</dt><dd>{formatUsd(amount)}</dd></div>
          ))}
          <div className="flex justify-between gap-2 border-t pt-1 font-medium"><dt>{t('pay.total')}</dt><dd>{formatUsd(n.totalUsd)}</dd></div>
          {Number(n.guaranteeUsd) > 0 && (
            <div className="flex justify-between gap-2"><dt>{t('pay.guarantee')}</dt><dd>{formatUsd(n.guaranteeUsd)}</dd></div>
          )}
        </dl>
        <div><span className="text-muted-foreground">{t('pay.reference')}: </span><span className="font-mono">{n.paymentReference}</span></div>
        {!officer && !n.declaredOn && <p className="whitespace-pre-line text-muted-foreground">{t('pay.steps')}</p>}
        {n.rejectedNote && !n.declaredOn && <p className="text-destructive">{t('pay.rejected', { note: n.rejectedNote })}</p>}
        {awaiting && !officer && <p>{t('pay.declared', { date: formatDate(n.declaredOn!, i18n.language) })}</p>}
        {officer && awaiting && (
          <div className="grid gap-2">
            <Label htmlFor="pay-note">{t('rev.reason')}</Label>
            <Textarea id="pay-note" value={note} onChange={(e) => setNote(e.target.value)} rows={2} />
          </div>
        )}
      </CardContent>
      {!officer && !n.declaredOn && (
        <CardFooter><Button disabled={declare.isPending} onClick={() => declare.mutate()}>{t('pay.declare')}</Button></CardFooter>
      )}
      {officer && awaiting && (
        <CardFooter className="flex-wrap justify-end gap-2">
          <Button variant="outline" disabled={decide.isPending} onClick={() => (note.trim() ? decide.mutate(false) : toast.error(t('rev.reason.need')))}>
            {t('pay.reject')}
          </Button>
          <Button disabled={decide.isPending} onClick={() => decide.mutate(true)}>{t('pay.confirm')}</Button>
        </CardFooter>
      )}
    </Card>
  )
}

/** Officer: after the payment is confirmed (clock ISSUE_LICENCE, art. 26), issue the licence. */
export function IssuePanel({ a }: { a: ApplicationView }) {
  const { t } = useTranslation()
  const refresh = useInvalidate(a.id)
  const issue = useMutation({ mutationFn: () => api.issueLicence(a.id), onSuccess: () => { refresh(); toast.success(t('web.decided')) }, onError: fail(t) })
  if (a.clock?.kind !== 'ISSUE_LICENCE') return null
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('issue.title')}</CardTitle>
        <CardDescription>{t('issue.help')}</CardDescription>
      </CardHeader>
      <CardFooter><Button disabled={issue.isPending} onClick={() => issue.mutate()}>{t('issue.btn')}</Button></CardFooter>
    </Card>
  )
}

/** The issued licence and the site notice to print (arts. 26, 27). */
export function LicencePanel({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  if (!a.licenceNumber) return null
  return (
    <Card className="border-success">
      <CardHeader>
        <CardTitle>{t('licence.title')}</CardTitle>
        <CardDescription>{t('licence.number', { n: a.licenceNumber, date: formatDate(a.licenceIssuedOn!, i18n.language) })}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2 text-sm">
        <a className="underline-offset-4 hover:underline" href={api.licencePdfUrl(a.id)} target="_blank" rel="noreferrer">{t('licence.pdf')}</a>
        <a className="underline-offset-4 hover:underline" href={api.siteNoticeUrl(a.id)} target="_blank" rel="noreferrer">{t('licence.notice')}</a>
        {a.useLicenceNumber && (
          <a className="underline-offset-4 hover:underline" href={api.useLicenceUrl(a.id)} target="_blank" rel="noreferrer">
            {t('act.viewUse')} · {t('ul.number', { n: a.useLicenceNumber, date: formatDate(a.useLicenceIssuedOn!, i18n.language) })}
          </a>
        )}
        {!a.useLicenceNumber && <p className="text-muted-foreground">{t('licence.noticeHelp')}</p>}
      </CardContent>
    </Card>
  )
}
