import { SiteVisitsPanel } from '@/pages/inspector-pages'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router'
import { toast } from 'sonner'
import { ClockPanel } from '@/components/clock-badge'
import { ConsultationsPanel } from '@/components/consultations-panel'
import { DocumentsPanel } from '@/components/documents-panel'
import { DraftSubmitPanel } from '@/components/draft-submit-panel'
import { FeesPanel, IssuePanel, LicencePanel } from '@/components/fees-panels'
import { InspectionPanel, LapsePanel, UseLicencePanel, WorksExtensionDecisionPanel, WorksPanel } from '@/components/works-panels'
import { ApplicantTechPanel, DirectorDecisionPanel, ExtensionDecisionPanel, ProposalPanel } from '@/components/licence-stage-panels'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, type ApplicationView } from '@/lib/api'
import { formatDate, formatUsd } from '@/lib/format'
import { OpinionsForApplicant } from '@/components/opinions-for-applicant'
import { timelineNote } from '@/lib/timeline'
import { CaseStepper } from '@/components/case-stepper'
import { PageHeader } from '@/components/page-header'

/** One application. `officer` / `director` add staff decisions; otherwise the applicant's actions are shown. */
export function ApplicationPage({ officer = false, director = false }: { officer?: boolean; director?: boolean }) {
  const { id = '' } = useParams()
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const q = useQuery({
    queryKey: ['application', id],
    queryFn: () => api.get(id),
    enabled: !!id,
    // Always re-read on opening: another person (MOP, the Director-General) may have moved the case meanwhile.
    staleTime: 0,
  })
  const [note, setNote] = useState('')
  const done = (a: ApplicationView) => {
    qc.setQueryData(['application', id], a)
    void qc.invalidateQueries({ queryKey: ['queue'] })
    setNote('')
    toast.success(t('web.decided'))
  }
  const fail = (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic'))
  const decide = useMutation({ mutationFn: (o: 'COMPLETE' | 'CORRECTIONS') => api.decide(id, o, note), onSuccess: done, onError: fail })
  const answer = useMutation({ mutationFn: () => api.corrections(id), onSuccess: done, onError: fail })

  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  const a = q.data
  const details: [string, string][] = [
    [t('f.name'), a.applicantName],
    [t('f.cadastral'), a.parcelCadastralId],
    [t('f.workType'), t(`work.${a.workType}`)],
    [t('f.use'), t(`use.${a.buildingUse}`)],
    [t('f.floors'), String(a.floors)],
    [t('f.gross'), `${a.grossAreaM2} m²`],
    [t('f.cost'), formatUsd(a.costUsd)],
    [t('regime.label'), a.regime ? t(`regime.${a.regime.toLowerCase()}`) : '—'],
    [t('f.worksMonths'), a.works ? t('works.monthsN', { n: a.works.worksMonths }) : '—'],
  ]

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('case.eyebrow')} title={a.reference}
        description={`${a.parcelCadastralId} · ${t(`work.${a.workType}`)} · ${formatDate(a.submittedOn ?? a.createdOn, i18n.language)}`}>
        <Badge variant="outline">{t(`status.${a.status}`)}</Badge>
      </PageHeader>
      <CaseStepper status={a.status} />

      <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
        <div className="grid content-start gap-6">
          <Card>
            <CardHeader><CardTitle>{t('case.clock')}</CardTitle></CardHeader>
            <CardContent><ClockPanel clock={a.clock} /></CardContent>
          </Card>

          {officer && a.status === 'SUBMITTED' && (
            <Card>
              <CardHeader>
                <CardTitle>{t('web.decide')}</CardTitle>
                <CardDescription>DL 9/2022, art. 13.º(2)–(3)</CardDescription>
              </CardHeader>
              <CardContent className="grid gap-2">
                <Label htmlFor="note">{t('web.note')}</Label>
                <Textarea id="note" value={note} onChange={(e) => setNote(e.target.value)} rows={3} />
              </CardContent>
              <CardFooter className="justify-end">
                <Button variant="outline" disabled={decide.isPending} onClick={() => decide.mutate('CORRECTIONS')}>{t('web.askCorrections')}</Button>
                <Button disabled={decide.isPending} onClick={() => decide.mutate('COMPLETE')}>{t('web.complete')}</Button>
              </CardFooter>
            </Card>
          )}

          {officer && a.status === 'CONSULTATIONS' && <ConsultationsPanel application={a} />}
          {officer && a.status === 'TECH_REVIEW' && a.directLicence && <ConsultationsPanel application={a} withDecision={false} />}
          {(officer || director) && a.status === 'PRELIM_APPROVED' && <ExtensionDecisionPanel a={a} director={director} />}
          {officer && a.status === 'TECH_REVIEW' && <ProposalPanel a={a} />}
          {director && a.status === 'TECH_REVIEW' && <DirectorDecisionPanel a={a} />}
          {!officer && !director && a.status === 'PRELIM_APPROVED' && <ApplicantTechPanel a={a} />}
          {!officer && !director && a.status === 'DRAFT' && <DraftSubmitPanel a={a} />}
          {a.status === 'LICENCE_APPROVED' && <FeesPanel a={a} officer={officer || director} />}
          {officer && a.status === 'LICENCE_APPROVED' && <IssuePanel a={a} />}
          {a.embargoReference && (
            <Card className="border-destructive" role="alert">
              <CardHeader>
                <CardTitle>{t('embargo.title', { ref: a.embargoReference })}</CardTitle>
                <CardDescription>{t('embargo.body', { date: formatDate(a.embargoedOn, i18n.language) })}</CardDescription>
              </CardHeader>
              <CardFooter>
                <a className="text-sm underline-offset-4 hover:underline" href={`/stop-orders/${a.embargoReference}`}>{t('embargo.status')}</a>
              </CardFooter>
            </Card>
          )}
          {!officer && !director && !a.embargoReference && <WorksPanel a={a} />}
          {(officer || director) && <LapsePanel a={a} director={director} />}
          {(officer || director) && a.status === 'WORKS' && <WorksExtensionDecisionPanel a={a} director={director} />}
          {officer && a.status === 'INSPECTION_REQUESTED' && <InspectionPanel a={a} />}
          {officer && a.status === 'INSPECTION_APPROVED' && <UseLicencePanel a={a} />}
          <LicencePanel a={a} />

          {!officer && a.status === 'WAITING_APPLICANT' && (
            <Card className="border-warning">
              <CardHeader>
                <CardTitle>{t('act.answer.title')}</CardTitle>
                <CardDescription>{t('act.answer.body')}</CardDescription>
              </CardHeader>
              <CardFooter>
                <Button disabled={answer.isPending} onClick={() => answer.mutate()}>{t('web.sendCorrections')}</Button>
              </CardFooter>
            </Card>
          )}

          {!officer && !director && ['REFUSED', 'LAPSED', 'ARCHIVED'].includes(a.status) && (
            <Card className="border-destructive">
              <CardHeader>
                <CardTitle>{t(a.status === 'REFUSED' ? 'act.refused.title' : 'act.ended.title')}</CardTitle>
                <CardDescription>{t('act.challenge.body')}</CardDescription>
              </CardHeader>
            </Card>
          )}
          {!officer && !director && <OpinionsForApplicant a={a} />}
          <DocumentsPanel a={a} canUpload={!officer && !director} />
          {(officer || director) && ['LICENCE_ISSUED', 'WORKS', 'INSPECTION_REQUESTED', 'INSPECTION_APPROVED', 'COMPLETED', 'EMBARGOED'].includes(a.status) && (
            <SiteVisitsPanel applicationId={a.id} />
          )}

          <Card>
            <CardHeader><CardTitle>{t('case.timeline')}</CardTitle></CardHeader>
            <CardContent>
              <ol className="relative grid gap-4 border-l pl-5">
                {a.timeline.map((e, i) => (
                  <li key={i} className="relative">
                    <span className="absolute -left-[25px] top-1.5 size-2 rounded-full bg-primary" aria-hidden />
                    <div className="text-sm font-medium">{t(e.eventKey)}</div>
                    <div className="text-xs text-muted-foreground">
                      {formatDate(e.at, i18n.language)} · {t(`actor.${e.actor}`)}{e.article ? ` · ${e.article}` : ''}
                    </div>
                    {e.note && <p className="mt-1 text-sm">{timelineNote(e.eventKey, e.note, t)}</p>}
                  </li>
                ))}
              </ol>
            </CardContent>
          </Card>
        </div>

        <Card className="content-start">
          <CardHeader><CardTitle>{t('case.details')}</CardTitle></CardHeader>
          <CardContent>
            <dl className="grid gap-3 text-sm">
              {details.map(([k, v]) => (
                <div key={k} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] gap-2">
                  <dt className="text-muted-foreground">{k}</dt>
                  <dd className="break-words">{v}</dd>
                </div>
              ))}
            </dl>
            {a.description && <p className="mt-4 text-sm text-muted-foreground">{a.description}</p>}
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
