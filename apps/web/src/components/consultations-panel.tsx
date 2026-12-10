import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ClockBadge } from '@/components/clock-badge'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useCaseRules } from '@/lib/rules'
import { api, ApiError, CONSULTATION_BODIES, type ApplicationView, type ConsultationBody } from '@/lib/api'
import { formatDate } from '@/lib/format'

/**
 * Officer view of external opinions (DL 9/2022 art. 15(3)) and the preliminary design decision (art. 13(4)).
 * Each body has its own 30-working-day clock. The server enforces every rule; this only shows and sends.
 */
export function ConsultationsPanel({ application, withDecision = true }: { application: ApplicationView; withDecision?: boolean }) {
  const { t, i18n } = useTranslation()
  const rules = useCaseRules(application)
  const qc = useQueryClient()
  const id = application.id
  const list = useQuery({ queryKey: ['consultations', id], queryFn: () => api.consultations(id) })
  const [picked, setPicked] = useState<ConsultationBody[]>([])
  const [note, setNote] = useState('')
  const fail = (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic'))

  const send = useMutation({
    mutationFn: () => api.sendConsultations(id, picked),
    onSuccess: (rows) => {
      qc.setQueryData(['consultations', id], rows)
      setPicked([])
      toast.success(t('web.decided'))
    },
    onError: fail,
  })
  const decide = useMutation({
    mutationFn: (o: 'APPROVE' | 'REFUSE') => api.preliminary(id, o, note),
    onSuccess: (a) => {
      qc.setQueryData(['application', id], a)
      void qc.invalidateQueries({ queryKey: ['queue'] })
      void qc.invalidateQueries({ queryKey: ['consultations', id] })
      toast.success(t('web.decided'))
    },
    onError: fail,
  })

  const rows = list.data ?? []
  const asked = new Set(rows.map((r) => r.body))
  const toggle = (b: ConsultationBody) => setPicked((p) => (p.includes(b) ? p.filter((x) => x !== b) : [...p, b]))

  return (
    <>
      <Card>
        <CardHeader>
          <CardTitle>{t('case.consultations')}</CardTitle>
          <CardDescription>DL 9/2022, art. 15.º(3) · {t('consult.noEffect')}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-4">
          {rows.length === 0 && !list.isPending && <p className="text-sm text-muted-foreground">{t('consult.none')}</p>}
          <ul className="grid gap-3">
            {rows.map((c) => (
              <li key={c.id} className="rounded-md border p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-medium">{t(`body.${c.body}`)}</span>
                  {c.result ? (
                    <Badge variant={c.result === 'UNFAVOURABLE' ? 'destructive' : c.result === 'CONDITIONAL' ? 'warning' : 'outline'}>
                      {t(`opinion.${c.result}`)}{c.tacit ? ` (${t('consult.tacit')})` : ''}
                    </Badge>
                  ) : (
                    <span className="flex items-center gap-2 text-xs text-muted-foreground">
                      {c.clock?.overdue ? t('consult.overdue') : t('consult.pending')}
                      <ClockBadge clock={c.clock} />
                    </span>
                  )}
                </div>
                <div className="text-xs text-muted-foreground">{t('consult.sentOn', { date: formatDate(c.sentOn, i18n.language) })}</div>
                {c.note && <p className="mt-1 text-sm">{c.note}</p>}
              </li>
            ))}
          </ul>

          <fieldset className="grid gap-2">
            <legend className="mb-1 text-sm font-medium">{t('consult.pick')}</legend>
            {CONSULTATION_BODIES.filter((b) => !asked.has(b) && (rules?.consultedBodies.includes(b) ?? false)).map((b) => (
              <label key={b} className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={picked.includes(b)} onChange={() => toggle(b)} />
                {t(`body.${b}`)}
              </label>
            ))}
          </fieldset>
        </CardContent>
        <CardFooter className="justify-end">
          <Button disabled={send.isPending || picked.length === 0} onClick={() => send.mutate()}>{t('rev.consult.btn')}</Button>
        </CardFooter>
      </Card>

      {withDecision && (
        <Card>
          <CardHeader>
            <CardTitle>{t('prelim.title')}</CardTitle>
            <CardDescription>{t('prelim.help')}</CardDescription>
          </CardHeader>
          <CardContent className="grid gap-2">
            <Label htmlFor="prelim-note">{t('rev.reason')}</Label>
            <Textarea id="prelim-note" value={note} onChange={(e) => setNote(e.target.value)} rows={3} />
          </CardContent>
          <CardFooter className="justify-end">
            <Button variant="outline" disabled={decide.isPending} onClick={() => (note.trim() ? decide.mutate('REFUSE') : toast.error(t('rev.reason.need')))}>
              {t('prelim.refuse')}
            </Button>
            <Button disabled={decide.isPending} onClick={() => decide.mutate('APPROVE')}>{t('rev.approvePrelim')}</Button>
          </CardFooter>
        </Card>
      )}
    </>
  )
}
