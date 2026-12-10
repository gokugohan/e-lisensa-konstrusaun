import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ClockBadge } from '@/components/clock-badge'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { NativeSelect, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, type BodyConsultationView, type Opinion } from '@/lib/api'
import { formatDate } from '@/lib/format'
import { PageHeader } from '@/components/page-header'
import { EmptyList, ListCard, Segmented } from '@/components/list-toolbar'

const OPINIONS: Opinion[] = ['FAVOURABLE', 'CONDITIONAL', 'UNFAVOURABLE']

/** An external body's requests for an opinion (DL 9/2022 art. 15). It sees the works, never the applicant. */
export function BodyPage() {
  const { t } = useTranslation()
  const [tab, setTab] = useState<'open' | 'done'>('open')
  const q = useQuery({ queryKey: ['body-consultations'], queryFn: () => api.bodyConsultations(), refetchInterval: 60_000 })

  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  const open = q.data.filter((c) => !c.answeredOn)
  const done = q.data.filter((c) => c.answeredOn)
  const shown = tab === 'open' ? open : done

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('bodyportal.title')} description={t('bodyportal.noApplicant')} />
      <div>
        <Segmented label={t('queue.filter')} value={tab} onChange={setTab} options={[
          { value: 'open', label: t('bodyportal.tab.open'), count: open.length },
          { value: 'done', label: t('bodyportal.tab.done'), count: done.length },
        ]} />
      </div>
      {shown.length === 0 && <ListCard><EmptyList text={t(tab === 'open' && q.data.length > 0 ? 'bodyportal.allAnswered' : 'bodyportal.empty')} /></ListCard>}
      {shown.map((c) => <Request key={c.id} c={c} />)}
    </div>
  )
}

function Request({ c }: { c: BodyConsultationView }) {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const [result, setResult] = useState<Opinion>('FAVOURABLE')
  const [note, setNote] = useState('')
  const give = useMutation({
    mutationFn: () => api.giveOpinion(c.id, result, note),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['body-consultations'] })
      toast.success(t('bodyportal.sent'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
  const rows: [string, string][] = [
    [t('f.cadastral'), c.parcelCadastralId],
    [t('f.workType'), t(`work.${c.workType}`)],
    [t('f.use'), t(`use.${c.buildingUse}`)],
    [t('f.floors'), String(c.floors)],
    [t('f.gross'), `${c.grossAreaM2} m²`],
  ]
  const needsReason = result !== 'FAVOURABLE' && !note.trim()
  const docs = useQuery({ queryKey: ['body-documents', c.id], queryFn: () => api.bodyDocuments(c.id) })

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-3">
          <CardTitle>{c.reference}</CardTitle>
          <Badge variant="outline">{t(`body.${c.body}`)}</Badge>
          {c.result ? <Badge>{t(`opinion.${c.result}`)}</Badge> : <ClockBadge clock={c.clock} />}
        </div>
        <CardDescription>
          {c.answeredOn
            ? t('bodyportal.answered', { date: formatDate(c.answeredOn, i18n.language) })
            : t('consult.sentOn', { date: formatDate(c.sentOn, i18n.language) })}
          {' · DL 9/2022, art. 15.º(3)'}
        </CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3">
        <dl className="grid gap-2 text-sm sm:grid-cols-2">
          {rows.map(([k, v]) => (
            <div key={k} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] gap-2">
              <dt className="text-muted-foreground">{k}</dt>
              <dd className="break-words">{v}</dd>
            </div>
          ))}
        </dl>
        {c.description && <p className="text-sm text-muted-foreground">{c.description}</p>}
        {(docs.data?.length ?? 0) > 0 && (
          <div>
            <div className="mb-1 text-sm font-medium">{t('docs.title')}</div>
            <ul className="grid gap-1 text-sm">
              {docs.data?.map((d) => (
                <li key={d.id}>
                  <a className="underline-offset-4 hover:underline" href={api.bodyDocumentUrl(c.id, d.id)}>{t(`doc.${d.kind}`)}</a>
                  <span className="text-xs text-muted-foreground"> · {d.fileName}</span>
                </li>
              ))}
            </ul>
          </div>
        )}
        {c.note && <p className="text-sm">{c.note}</p>}
        {!c.answeredOn && (
          <div className="grid gap-2 border-t pt-3">
            <Label htmlFor={`op-${c.id}`}>{t('bodyportal.give')}</Label>
            <NativeSelect id={`op-${c.id}`} value={result} onChange={(e) => setResult(e.target.value as Opinion)}>
              {OPINIONS.map((o) => <option key={o} value={o}>{t(`opinion.${o}`)}</option>)}
            </NativeSelect>
            <Textarea value={note} onChange={(e) => setNote(e.target.value)} rows={3} aria-label={t('rev.reason')} />
            <p className="text-xs text-muted-foreground">{t('bodyportal.reasonHint')}</p>
          </div>
        )}
      </CardContent>
      {!c.answeredOn && (
        <CardFooter className="justify-end">
          <Button disabled={give.isPending || needsReason} onClick={() => give.mutate()}>{t('bodyportal.send')}</Button>
        </CardFooter>
      )}
    </Card>
  )
}
