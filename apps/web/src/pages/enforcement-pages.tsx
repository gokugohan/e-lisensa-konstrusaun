import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, NativeSelect, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, APPEAL_KINDS, HOWS, OFFENCES, OUTCOMES, PARTIES, type AppealKind, type EnforcementCaseView, type How, type Measure, type MeasureKind, type Offence, type Party } from '@/lib/api'
import { formatDate, formatUsd } from '@/lib/format'
import { useSession } from '@/lib/session'
import { SiteVisitsPanel } from '@/pages/inspector-pages'
import { PageHeader } from '@/components/page-header'
import { EmptyList, ListCard, matches, Segmented, SearchBox, Th } from '@/components/list-toolbar'
import { Table, TableBody, TableCell, TableHeader, TableRow } from '@/components/ui/table'
import { Plus, X } from 'lucide-react'

/**
 * Enforcement (Law 1/2025) and fines (DL 9/2022 art. 46). The server enforces who may act, when and with what reasons;
 * these screens only show the open step for the signed-in role.
 */
function useCaseAction<T>(id: string, fn: (v: T) => Promise<EnforcementCaseView>, onDone?: () => void) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: (c) => {
      qc.setQueryData(['enforcement', id], c)
      void qc.invalidateQueries({ queryKey: ['enforcement-list'] })
      onDone?.()
      toast.success(t('web.decided'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
}

/** History notes that carry codes (the offence) are shown in words; free text stays as written. */
export function eventNote(key: string, note: string, t: (k: string) => string) {
  if (key === 'enf.ev.stopOrdered') return t(`enf.offence.${note}`)
  if (key === 'enf.ev.notified') {
    const [party, how] = note.split(' · ')
    return `${t(`enf.party.${party}`)} · ${t(`enf.how.${how}`)}`
  }
  if (key === 'enf.ev.appealFiled') return t(`enf.appealKind.${note}`)
  if (key === 'enf.ev.appealDecided') {
    const [kind, outcome] = note.split(' · ')
    return `${t(`enf.appealKind.${kind}`)} · ${t(`enf.outcome.${outcome}`)}`
  }
  if (key === 'enf.ev.fined') {
    const [offence, amount] = note.split(' · ')
    return amount ? `${t(`enf.offence.${offence}`)} · ${amount}` : note
  }
  return note
}

const STATUS_TONE: Record<string, 'outline' | 'destructive' | 'warning'> = {
  STOP_ORDERED: 'warning', CONFIRMED: 'destructive', DECIDED: 'outline', LAPSED: 'outline', CLOSED: 'outline', NOT_CONFIRMED: 'outline',
}

/** The list of enforcement cases; the inspector opens a new stop order from the header. */
type EnfFilter = 'open' | 'confirm' | 'all'
const ENDED = new Set(['CLOSED', 'LAPSED', 'NOT_CONFIRMED'])

export function EnforcementListPage() {
  const { t, i18n } = useTranslation()
  const { isTechnician } = useSession()
  const [filter, setFilter] = useState<EnfFilter>('open')
  const [search, setSearch] = useState('')
  const [creating, setCreating] = useState(false)
  const q = useQuery({ queryKey: ['enforcement-list'], queryFn: () => api.enforcementCases(), refetchInterval: 60_000 })
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  const all = q.data ?? []
  const inFilter = (c: EnforcementCaseView) => filter === 'all' ? true : filter === 'confirm' ? c.status === 'STOP_ORDERED' : !ENDED.has(c.status)
  const shown = all.filter(inFilter).filter((c) => matches(search, c.reference, c.parcelCadastralId, c.location))
  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.enforcement')} description={t('enf.lead')}
        actions={isTechnician && (
          <Button onClick={() => setCreating((v) => !v)} aria-expanded={creating} variant={creating ? 'outline' : 'default'}>
            {creating ? <X className="size-4" aria-hidden /> : <Plus className="size-4" aria-hidden />}{t(creating ? 'web.cancel' : 'enf.newStopOrder')}
          </Button>
        )} />
      {isTechnician && creating && <OpenStopOrder />}
      <ListCard
        toolbar={<>
          <Segmented label={t('queue.filter')} value={filter} onChange={setFilter} options={[
            { value: 'open', label: t('enf.f.open'), count: all.filter((c) => !ENDED.has(c.status)).length },
            { value: 'confirm', label: t('enf.f.confirm'), count: all.filter((c) => c.status === 'STOP_ORDERED').length },
            { value: 'all', label: t('queue.f.all'), count: all.length },
          ]} />
          <SearchBox value={search} onChange={setSearch} placeholder={t('enf.search')} />
        </>}
        footer={t('queue.count', { n: shown.length, total: all.length })}>
        {q.isPending ? <p className="p-6 text-sm text-muted-foreground">{t('web.loading')}</p>
          : shown.length === 0 ? <EmptyList text={t(search.trim() ? 'queue.noMatch' : 'enf.none')} /> : (
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow className="hover:bg-transparent">
                <Th>{t('enf.col.ref')}</Th><Th>{t('col.parcel')}</Th><Th>{t('enf.finding')}</Th><Th>{t('enf.location')}</Th><Th>{t('col.status')}</Th><Th>{t('enf.col.next')}</Th>
              </TableRow>
            </TableHeader>
            <TableBody>
              {shown.map((c) => (
                <TableRow key={c.id}>
                  <TableCell className="px-4 py-3 font-medium">
                    <Link className="text-primary underline-offset-4 hover:underline" to={`/enforcement/${c.id}`}>{c.reference}</Link>
                  </TableCell>
                  <TableCell className="px-4 py-3 font-mono text-xs">{c.parcelCadastralId}</TableCell>
                  <TableCell className="px-4 py-3">{t(`enf.offence.${c.finding}`)}</TableCell>
                  <TableCell className="max-w-56 truncate px-4 py-3 text-muted-foreground">{c.location}</TableCell>
                  <TableCell className="px-4 py-3"><Badge variant={STATUS_TONE[c.status]}>{t(`enf.status.${c.status}`)}</Badge></TableCell>
                  <TableCell className="px-4 py-3 text-xs text-muted-foreground">
                    {c.status === 'STOP_ORDERED' ? t('enf.confirmBy', { date: formatDate(c.confirmDueOn, i18n.language) })
                      : c.status === 'CONFIRMED' ? t('enf.decideBy', { date: formatDate(c.decisionDueOn, i18n.language) }) : '—'}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </ListCard>
    </div>
  )
}

/** Inspector, art. 4: record the finding and order the works to stop. */
function OpenStopOrder() {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [f, setF] = useState({ parcelCadastralId: '', location: '', finding: 'NO_LICENCE' as Offence, description: '', licenceReference: '' })
  const open = useMutation({
    mutationFn: () => api.openStopOrder(f),
    onSuccess: (c) => {
      void qc.invalidateQueries({ queryKey: ['enforcement-list'] })
      toast.success(t('enf.opened', { ref: c.reference }))
      void navigate(`/enforcement/${c.id}`)
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value })
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.new')}</CardTitle>
        <CardDescription>Lei 1/2025, art. 4.º</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3 sm:grid-cols-2">
        <div className="grid gap-1"><Label htmlFor="e-parcel">{t('f.cadastral')}</Label><Input id="e-parcel" placeholder="DIL-DAL-03044" value={f.parcelCadastralId} onChange={set('parcelCadastralId')} /></div>
        <div className="grid gap-1"><Label htmlFor="e-location">{t('enf.location')}</Label><Input id="e-location" value={f.location} onChange={set('location')} /></div>
        <div className="grid gap-1">
          <Label htmlFor="e-finding">{t('enf.finding')}</Label>
          <NativeSelect id="e-finding" value={f.finding} onChange={set('finding')}>
            {OFFENCES.map((o) => <option key={o} value={o}>{t(`enf.offence.${o}`)}</option>)}
          </NativeSelect>
        </div>
        <div className="grid gap-1"><Label htmlFor="e-licence">{t('enf.licenceRef')}</Label><Input id="e-licence" placeholder="LC-2026-0001" value={f.licenceReference} onChange={set('licenceReference')} /></div>
        <div className="grid gap-1 sm:col-span-2"><Label htmlFor="e-description">{t('enf.description')}</Label><Textarea id="e-description" rows={2} value={f.description} onChange={set('description')} /></div>
      </CardContent>
      <CardFooter className="justify-end">
        <Button disabled={open.isPending || !f.parcelCadastralId || !f.location.trim() || !f.description.trim()} onClick={() => open.mutate()}>
          {t('enf.issue')}
        </Button>
      </CardFooter>
    </Card>
  )
}

/** One enforcement case, with the actions of the signed-in role. */
export function EnforcementCasePage() {
  const { id = '' } = useParams()
  const { t, i18n } = useTranslation()
  const { isTechnician, isDirector, isHeadOfService } = useSession()
  const q = useQuery({ queryKey: ['enforcement', id], queryFn: () => api.enforcementCase(id), staleTime: 0 })
  const confirm = useCaseAction<void>(id, () => api.confirmStopOrder(id))
  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  const c = q.data
  const decider = c.decidedBy === 'DIRECTOR' ? isDirector : isHeadOfService
  const details: [string, string][] = [
    [t('f.cadastral'), c.parcelCadastralId],
    [t('enf.location'), c.location],
    [t('enf.finding'), t(`enf.offence.${c.finding}`)],
    [t('enf.stopOrderOn'), formatDate(c.stopOrderOn, i18n.language)],
    [t('enf.licenceRef'), c.applicationReference ?? '—'],
  ]

  return (
    <div className="grid gap-6">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold tracking-tight">{c.reference}</h1>
        <Badge variant={STATUS_TONE[c.status]}>{t(`enf.status.${c.status}`)}</Badge>
        <a className="text-sm underline-offset-4 hover:underline" href={api.stopOrderNoticeUrl(c.id)} target="_blank" rel="noreferrer">{t('enf.noticePdf')}</a>
      </div>
      <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
        <div className="grid content-start gap-6">
          {c.status === 'STOP_ORDERED' && (
            <Card className="border-warning">
              <CardHeader>
                <CardTitle>{t('enf.confirm')}</CardTitle>
                <CardDescription>{t('enf.confirmHelp')} {t('enf.confirmBy', { date: formatDate(c.confirmDueOn, i18n.language) })}</CardDescription>
              </CardHeader>
              {isHeadOfService && <ConfirmOrRefuse id={c.id} confirm={() => confirm.mutate()} confirming={confirm.isPending} />}
            </Card>
          )}
          {c.status === 'CONFIRMED' && decider && <DecidePanel c={c} />}
          {c.status === 'CONFIRMED' && !decider && (
            <p className="text-sm text-muted-foreground">{t('enf.waitDecision', { date: formatDate(c.decisionDueOn, i18n.language) })}</p>
          )}
          {c.decision && (
            <Card>
              <CardHeader>
                <CardTitle>{t(`enf.measure.${c.decision}`)}</CardTitle>
                <CardDescription>{t('enf.deadlineIs', { date: formatDate(c.decisionDeadline, i18n.language) })} · Lei 1/2025, art. 7.º</CardDescription>
              </CardHeader>
              <CardContent className="grid gap-2 text-sm">
                <p>{c.decisionNote}</p>
                {c.legalisationReference && <p>{t('enf.legalisationIs', { ref: c.legalisationReference })}</p>}
                {c.closedNote && <p className="text-muted-foreground">{t('enf.closedNote', { note: c.closedNote })}</p>}
              </CardContent>
              {isTechnician && c.status === 'DECIDED' && <FollowUp c={c} />}
            </Card>
          )}
          {c.notConfirmedNote && (
            <Card>
              <CardHeader>
                <CardTitle>{t('enf.status.NOT_CONFIRMED')}</CardTitle>
                <CardDescription>Lei 1/2025, art. 5.º(5)</CardDescription>
              </CardHeader>
              <CardContent className="text-sm">{c.notConfirmedNote}</CardContent>
            </Card>
          )}
          {(c.status === 'CONFIRMED' || c.status === 'DECIDED' || c.measures.length > 0) && (
            <MeasuresPanel c={c} canOrder={isHeadOfService} canRecord={isTechnician} />
          )}
          <ReportPanel c={c} canEdit={isTechnician} />
          <FinesPanel c={c} canIssue={isTechnician} />
          <AppealsPanel c={c} canFile={isTechnician || isHeadOfService} canDecide={isHeadOfService} />
          <SiteVisitsPanel enforcementCaseId={c.id} />
          <Card>
            <CardHeader><CardTitle>{t('case.timeline')}</CardTitle></CardHeader>
            <CardContent>
              <ol className="relative grid gap-4 border-l pl-5">
                {c.timeline.map((e, i) => (
                  <li key={i} className="relative">
                    <span className="absolute -left-[25px] top-1.5 size-2 rounded-full bg-primary" aria-hidden />
                    <div className="text-sm font-medium">{t(e.eventKey)}</div>
                    <div className="text-xs text-muted-foreground">{formatDate(e.at, i18n.language)} · {t(`actor.${e.actor}`)}{e.article ? ` · ${e.article}` : ''}</div>
                    {e.note && <p className="mt-1 text-sm">{eventNote(e.eventKey, e.note, t)}</p>}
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
                <div key={k} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] gap-2"><dt className="text-muted-foreground">{k}</dt><dd className="break-words">{v}</dd></div>
              ))}
            </dl>
            <p className="mt-4 text-sm text-muted-foreground">{c.description}</p>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}

/** Art. 7: legalise, correct or demolish, with reasons and the offender's deadline (legal setting 17 decides who). */
function DecidePanel({ c }: { c: EnforcementCaseView }) {
  const { t, i18n } = useTranslation()
  const [measure, setMeasure] = useState<Measure>('LEGALISE')
  const [note, setNote] = useState('')
  const [deadline, setDeadline] = useState('')
  const decide = useCaseAction<void>(c.id, () => api.decideMeasure(c.id, measure, note, deadline))
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.decideTitle')}</CardTitle>
        <CardDescription>{t('enf.decideHelp')} {t('enf.decideBy', { date: formatDate(c.decisionDueOn, i18n.language) })}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3">
        <div className="grid gap-1">
          {(['LEGALISE', 'CORRECT', 'DEMOLISH'] as const).map((m) => (
            <label key={m} className="flex items-center gap-2 text-sm">
              <input type="radio" name="measure" checked={measure === m} onChange={() => setMeasure(m)} />{t(`enf.measure.${m}`)}
            </label>
          ))}
        </div>
        <div className="grid gap-1"><Label htmlFor="e-deadline">{t('enf.deadline')}</Label><Input id="e-deadline" type="date" className="max-w-48" value={deadline} onChange={(e) => setDeadline(e.target.value)} /></div>
        <div className="grid gap-1"><Label htmlFor="e-note">{t('rev.reason')}</Label><Textarea id="e-note" rows={2} value={note} onChange={(e) => setNote(e.target.value)} /></div>
      </CardContent>
      <CardFooter className="justify-end">
        <Button disabled={decide.isPending || !deadline} onClick={() => (note.trim() ? decide.mutate() : toast.error(t('rev.reason.need')))}>{t('enf.decideBtn')}</Button>
      </CardFooter>
    </Card>
  )
}

/** Technician: link the legalisation application (art. 13), then close when the measure is carried out. */
function FollowUp({ c }: { c: EnforcementCaseView }) {
  const { t } = useTranslation()
  const [ref, setRef] = useState('')
  const [note, setNote] = useState('')
  const link = useCaseAction<void>(c.id, () => api.linkLegalisation(c.id, ref), () => setRef(''))
  const close = useCaseAction<void>(c.id, () => api.closeEnforcement(c.id, note))
  return (
    <CardContent className="grid gap-3 border-t pt-4">
      {c.decision === 'LEGALISE' && !c.legalisationReference && (
        <div className="flex flex-wrap items-end gap-2">
          <div className="grid gap-1"><Label htmlFor="e-leg">{t('enf.legalisationRef')}</Label><Input id="e-leg" placeholder="LC-2026-0001" value={ref} onChange={(e) => setRef(e.target.value)} /></div>
          <Button variant="outline" size="sm" disabled={link.isPending || !ref.trim()} onClick={() => link.mutate()}>{t('enf.link')}</Button>
        </div>
      )}
      <div className="grid gap-1"><Label htmlFor="e-close">{t('enf.closeNote')}</Label><Textarea id="e-close" rows={2} value={note} onChange={(e) => setNote(e.target.value)} /></div>
      <div><Button size="sm" disabled={close.isPending} onClick={() => (note.trim() ? close.mutate() : toast.error(t('rev.reason.need')))}>{t('enf.close')}</Button></div>
    </CardContent>
  )
}

/** DL 9/2022 art. 46: fines within the legal range; paid at the bank (MOP confirms) or contested in court. */
function FinesPanel({ c, canIssue }: { c: EnforcementCaseView; canIssue: boolean }) {
  const { t, i18n } = useTranslation()
  const [f, setF] = useState({ offence: c.finding, company: false, amountUsd: '', offenderName: '', reasons: '' })
  const issue = useCaseAction<void>(c.id, () => api.issueFine(c.id, { ...f, amountUsd: Number(f.amountUsd) }),
    () => setF({ ...f, amountUsd: '', offenderName: '', reasons: '' }))
  const paid = useCaseAction<string>(c.id, (fineId) => api.finePaid(fineId))
  const contested = useCaseAction<string>(c.id, (fineId) => api.fineContested(fineId))
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.fines')}</CardTitle>
        <CardDescription>DL 9/2022, art. 46.º</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        {c.fines.length === 0 && <p className="text-muted-foreground">{t('enf.noFines')}</p>}
        {c.fines.map((x) => (
          <div key={x.id} className="flex flex-wrap items-center justify-between gap-2 rounded-md border p-2">
            <div>
              <div className="font-medium">{formatUsd(x.amountUsd)} · {t(`enf.offence.${x.offence}`)}{x.company ? ` · ${t('enf.company')}` : ''}</div>
              <div className="text-xs text-muted-foreground">{x.offenderName} · {formatDate(x.issuedOn, i18n.language)} · {t(`enf.fineStatus.${x.status}`)}</div>
              <div className="text-xs">
                <span className="text-muted-foreground">{t('pay.reference')}: </span><span className="font-mono">{x.paymentReference}</span>
                {' · '}<a className="underline-offset-4 hover:underline" href={api.fineNoticeUrl(x.id)} target="_blank" rel="noreferrer">{t('enf.fineNotice')}</a>
              </div>
            </div>
            {canIssue && x.status === 'ISSUED' && (
              <div className="flex gap-2">
                <Button size="sm" variant="outline" disabled={contested.isPending} onClick={() => contested.mutate(x.id)}>{t('enf.contested')}</Button>
                <Button size="sm" disabled={paid.isPending} onClick={() => paid.mutate(x.id)}>{t('enf.paid')}</Button>
              </div>
            )}
          </div>
        ))}
        {canIssue && (
          <div className="grid gap-2 border-t pt-3 sm:grid-cols-2">
            <div className="grid gap-1">
              <Label htmlFor="f-offence">{t('enf.offence')}</Label>
              <NativeSelect id="f-offence" value={f.offence} onChange={(e) => setF({ ...f, offence: e.target.value as Offence })}>
                {OFFENCES.map((o) => <option key={o} value={o}>{t(`enf.offence.${o}`)}</option>)}
              </NativeSelect>
            </div>
            <label className="flex items-center gap-2 self-end text-sm">
              <input type="checkbox" checked={f.company} onChange={(e) => setF({ ...f, company: e.target.checked })} />{t('enf.company')}
            </label>
            <div className="grid gap-1"><Label htmlFor="f-amount">{t('enf.amount')}</Label><Input id="f-amount" type="number" inputMode="decimal" value={f.amountUsd} onChange={(e) => setF({ ...f, amountUsd: e.target.value })} /></div>
            <div className="grid gap-1"><Label htmlFor="f-offender">{t('enf.offender')}</Label><Input id="f-offender" value={f.offenderName} onChange={(e) => setF({ ...f, offenderName: e.target.value })} /></div>
            <div className="grid gap-1 sm:col-span-2"><Label htmlFor="f-reasons">{t('rev.reason')}</Label><Textarea id="f-reasons" rows={2} value={f.reasons} onChange={(e) => setF({ ...f, reasons: e.target.value })} /></div>
            <div className="sm:col-span-2"><Button size="sm" disabled={issue.isPending || !f.amountUsd || !f.offenderName.trim() || !f.reasons.trim()} onClick={() => issue.mutate()}>{t('enf.issueFine')}</Button></div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}

/** `YYYY-MM-DD` of today in Dili (the date fields default to it; the server rejects dates in the future). */
const todayInDili = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Dili' })

/**
 * The rest of the auto de notícia (Law 1/2025 art. 5(1)-(2)) and who was notified (art. 4; art. 5(6): the owner too).
 * Names are personal data: shown to MOP staff only, never on the public status or in the history (rule 6).
 */
function ReportPanel({ c, canEdit }: { c: EnforcementCaseView; canEdit: boolean }) {
  const { t, i18n } = useTranslation()
  const [r, setR] = useState({ foundAt: '', witnesses: c.witnesses ?? '', worksState: c.worksState ?? '' })
  const [n, setN] = useState<{ party: Party; recipient: string; notifiedOn: string; how: How }>({ party: 'OWNER', recipient: '', notifiedOn: todayInDili(), how: 'IN_PERSON' })
  const save = useCaseAction<void>(c.id, () => api.recordReport(c.id, {
    foundAt: new Date(r.foundAt || Date.now()).toISOString(), witnesses: r.witnesses.trim() || undefined, worksState: r.worksState.trim() }))
  const notify = useCaseAction<void>(c.id, () => api.notifyParty(c.id, { ...n, recipient: n.recipient.trim() }), () => setN({ ...n, recipient: '' }))
  const ownerMissing = !c.notifications.some((x) => x.party === 'OWNER')
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.report')}</CardTitle>
        <CardDescription>{t('enf.reportHelp')} · Lei 1/2025, art. 5.º(1)-(2), 5.º(6)</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-4 text-sm">
        {c.worksState && (
          <dl className="grid gap-1">
            {c.foundAt && <div><dt className="inline text-muted-foreground">{t('enf.foundAt')}: </dt><dd className="inline">{new Date(c.foundAt).toLocaleString(i18n.language, { timeZone: 'Asia/Dili', dateStyle: 'medium', timeStyle: 'short' })}</dd></div>}
            <div><dt className="inline text-muted-foreground">{t('enf.worksState')}: </dt><dd className="inline">{c.worksState}</dd></div>
            {c.witnesses && <div><dt className="inline text-muted-foreground">{t('enf.witnesses')}: </dt><dd className="inline">{c.witnesses}</dd></div>}
          </dl>
        )}
        {canEdit && (
          <div className="grid gap-2 sm:grid-cols-2">
            <div className="grid gap-1"><Label htmlFor="r-found">{t('enf.foundAt')}</Label><Input id="r-found" type="datetime-local" value={r.foundAt} onChange={(e) => setR({ ...r, foundAt: e.target.value })} /></div>
            <div className="grid gap-1"><Label htmlFor="r-witnesses">{t('enf.witnesses')}</Label><Input id="r-witnesses" value={r.witnesses} onChange={(e) => setR({ ...r, witnesses: e.target.value })} /></div>
            <div className="grid gap-1 sm:col-span-2"><Label htmlFor="r-state">{t('enf.worksState')}</Label><Textarea id="r-state" rows={2} value={r.worksState} onChange={(e) => setR({ ...r, worksState: e.target.value })} /></div>
            <div className="sm:col-span-2"><Button size="sm" disabled={save.isPending || !r.foundAt || !r.worksState.trim()} onClick={() => save.mutate()}>{t('enf.saveReport')}</Button></div>
          </div>
        )}

        <div className="grid gap-2 border-t pt-3">
          <h3 className="font-medium">{t('enf.notices')}</h3>
          <p className="text-xs text-muted-foreground">{t('enf.noticesHelp')}</p>
          {c.notifications.length === 0 && <p className="text-muted-foreground">{t('enf.noNotices')}</p>}
          {c.notifications.map((x) => (
            <div key={x.id} className="rounded-md border p-2">
              <span className="font-medium">{t(`enf.party.${x.party}`)}</span> · {x.recipient}
              <div className="text-xs text-muted-foreground">{formatDate(x.notifiedOn, i18n.language)} · {t(`enf.how.${x.how}`)}</div>
            </div>
          ))}
          {ownerMissing && <p className="rounded-md bg-warning/20 px-3 py-2 text-xs">{t('enf.noOwnerNotice')}</p>}
          {canEdit && (
            <div className="grid gap-2 sm:grid-cols-2">
              <div className="grid gap-1"><Label htmlFor="n-party">{t('enf.noticeParty')}</Label>
                <NativeSelect id="n-party" value={n.party} onChange={(e) => setN({ ...n, party: e.target.value as Party })}>
                  {PARTIES.map((p) => <option key={p} value={p}>{t(`enf.party.${p}`)}</option>)}
                </NativeSelect></div>
              <div className="grid gap-1"><Label htmlFor="n-recipient">{t('enf.recipient')}</Label><Input id="n-recipient" value={n.recipient} onChange={(e) => setN({ ...n, recipient: e.target.value })} /></div>
              <div className="grid gap-1"><Label htmlFor="n-date">{t('enf.noticeDate')}</Label><Input id="n-date" type="date" value={n.notifiedOn} max={todayInDili()} min={c.stopOrderOn} onChange={(e) => setN({ ...n, notifiedOn: e.target.value })} /></div>
              <div className="grid gap-1"><Label htmlFor="n-how">{t('enf.noticeHow')}</Label>
                <NativeSelect id="n-how" value={n.how} onChange={(e) => setN({ ...n, how: e.target.value as How })}>
                  {HOWS.map((h) => <option key={h} value={h}>{t(`enf.how.${h}`)}</option>)}
                </NativeSelect></div>
              <div className="sm:col-span-2"><Button size="sm" variant="outline" disabled={notify.isPending || !n.recipient.trim() || !n.notifiedOn} onClick={() => notify.mutate()}>{t('enf.addNotice')}</Button></div>
            </div>
          )}
        </div>
      </CardContent>
    </Card>
  )
}

/** Complaints, hierarchical appeals and court actions against the case's acts, and their outcome (Law 1/2025 art. 15). */
function AppealsPanel({ c, canFile, canDecide }: { c: EnforcementCaseView; canFile: boolean; canDecide: boolean }) {
  const { t, i18n } = useTranslation()
  const [a, setA] = useState<{ kind: AppealKind; against: string; filedOn: string; note: string }>({ kind: 'COMPLAINT', against: '', filedOn: todayInDili(), note: '' })
  const [out, setOut] = useState<Record<string, { outcome: (typeof OUTCOMES)[number]; note: string }>>({})
  const file = useCaseAction<void>(c.id, () => api.fileAppeal(c.id, { ...a, against: a.against.trim(), note: a.note.trim() || undefined }), () => setA({ ...a, against: '', note: '' }))
  const decide = useCaseAction<string>(c.id, (id) => api.appealOutcome(id, out[id]?.outcome ?? 'ACCEPTED', out[id]?.note.trim() ?? ''))
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.appeals')}</CardTitle>
        <CardDescription>{t('enf.appealsHelp')} · Lei 1/2025, art. 15.º</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        {c.appeals.length === 0 && <p className="text-muted-foreground">{t('enf.noAppeals')}</p>}
        {c.appeals.map((x) => {
          const o = out[x.id] ?? { outcome: 'ACCEPTED' as const, note: '' }
          return (
            <div key={x.id} className="grid gap-2 rounded-md border p-2">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-medium">{t(`enf.appealKind.${x.kind}`)}</span>
                <Badge variant={x.outcome === 'PENDING' ? 'warning' : 'outline'}>{t(`enf.outcome.${x.outcome}`)}</Badge>
                <span className="text-xs text-muted-foreground">{formatDate(x.filedOn, i18n.language)}</span>
              </div>
              <div>{x.against}{x.note && <span className="text-muted-foreground"> — {x.note}</span>}</div>
              {x.decisionNote && <div className="text-xs text-muted-foreground">{x.decidedOn && `${formatDate(x.decidedOn, i18n.language)} · `}{x.decisionNote}</div>}
              {canDecide && x.outcome === 'PENDING' && (
                <div className="grid gap-2 border-t pt-2 sm:grid-cols-[auto_1fr_auto]">
                  <NativeSelect aria-label={t('enf.outcomeLabel')} value={o.outcome} onChange={(e) => setOut({ ...out, [x.id]: { ...o, outcome: e.target.value as (typeof OUTCOMES)[number] } })}>
                    {OUTCOMES.map((v) => <option key={v} value={v}>{t(`enf.outcome.${v}`)}</option>)}
                  </NativeSelect>
                  <Input aria-label={t('rev.reason')} placeholder={t('rev.reason')} value={o.note} onChange={(e) => setOut({ ...out, [x.id]: { ...o, note: e.target.value } })} />
                  <Button size="sm" disabled={decide.isPending || !o.note.trim()} onClick={() => decide.mutate(x.id)}>{t('enf.recordOutcome')}</Button>
                </div>
              )}
            </div>
          )
        })}
        {canFile && (
          <div className="grid gap-2 border-t pt-3 sm:grid-cols-2">
            <div className="grid gap-1"><Label htmlFor="a-kind">{t('enf.appealType')}</Label>
              <NativeSelect id="a-kind" value={a.kind} onChange={(e) => setA({ ...a, kind: e.target.value as AppealKind })}>
                {APPEAL_KINDS.map((k) => <option key={k} value={k}>{t(`enf.appealKind.${k}`)}</option>)}
              </NativeSelect></div>
            <div className="grid gap-1"><Label htmlFor="a-date">{t('enf.filedOn')}</Label><Input id="a-date" type="date" value={a.filedOn} max={todayInDili()} min={c.stopOrderOn} onChange={(e) => setA({ ...a, filedOn: e.target.value })} /></div>
            <div className="grid gap-1 sm:col-span-2"><Label htmlFor="a-against">{t('enf.against')}</Label><Input id="a-against" value={a.against} onChange={(e) => setA({ ...a, against: e.target.value })} /></div>
            <div className="grid gap-1 sm:col-span-2"><Label htmlFor="a-note">{t('enf.appealNote')}</Label><Textarea id="a-note" rows={2} value={a.note} onChange={(e) => setA({ ...a, note: e.target.value })} /></div>
            <div className="sm:col-span-2"><Button size="sm" variant="outline" disabled={file.isPending || !a.against.trim() || !a.filedOn} onClick={() => file.mutate()}>{t('enf.fileAppeal')}</Button></div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}

/** Public, no login: the status of a stop order from its notice's QR code. No names, no description (rule 6). */
export function StopOrderStatusPage() {
  const { reference = '' } = useParams()
  const { t, i18n } = useTranslation()
  const q = useQuery({ queryKey: ['stop-order', reference], queryFn: () => api.stopOrderStatus(reference), retry: false })
  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t('enf.notFound')}</p>
  const s = q.data
  return (
    <Card className="mx-auto max-w-xl">
      <CardHeader>
        <div className="flex flex-wrap items-center gap-2">
          <CardTitle className="font-mono">{s.reference}</CardTitle>
          <Badge variant={STATUS_TONE[s.status]}>{t(`enf.status.${s.status}`)}</Badge>
        </div>
        <CardDescription>{t(`enf.public.${s.status}`)}</CardDescription>
      </CardHeader>
      <CardContent>
        <dl className="grid gap-2 text-sm">
          {([
            [t('f.cadastral'), s.parcelCadastralId],
            [t('enf.finding'), t(`enf.offence.${s.finding}`)],
            [t('enf.stopOrderOn'), formatDate(s.stopOrderOn, i18n.language)],
            ...(s.decision ? [[t('enf.decided'), `${t(`enf.measure.${s.decision}`)} · ${t('enf.deadlineIs', { date: formatDate(s.decisionDeadline, i18n.language) })}`]] : []),
            ...(s.measures ?? []).map((m) => [t(`enf.kind.${m.kind}`), t('enf.effectiveOn', { date: formatDate(m.effectiveOn, i18n.language) })]),
          ] as [string, string][]).map(([k, v]) => (
            <div key={k} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] gap-2"><dt className="text-muted-foreground">{k}</dt><dd>{v}</dd></div>
          ))}
        </dl>
      </CardContent>
    </Card>
  )
}

/** Head of service (dirigente máximo), art. 5(3)-(5): confirm the stop order, or refuse to confirm it with reasons. */
function ConfirmOrRefuse({ id, confirm, confirming }: { id: string; confirm: () => void; confirming: boolean }) {
  const { t } = useTranslation()
  const [note, setNote] = useState('')
  const refuse = useCaseAction<void>(id, () => api.notConfirmStopOrder(id, note), () => setNote(''))
  return (
    <>
      <CardContent className="grid gap-1">
        <Label htmlFor="e-refuse">{t('enf.refuseReason')}</Label>
        <Textarea id="e-refuse" rows={2} value={note} onChange={(e) => setNote(e.target.value)} />
      </CardContent>
      <CardFooter className="flex-wrap gap-2">
        <Button variant="outline" disabled={refuse.isPending}
          onClick={() => (note.trim() ? refuse.mutate() : toast.error(t('rev.reason.need')))}>{t('enf.notConfirm')}</Button>
        <Button disabled={confirming} onClick={confirm}>{t('enf.confirm')}</Button>
      </CardFooter>
    </>
  )
}

const KINDS: MeasureKind[] = ['SITE_SEALING', 'CESSATION_OF_USE', 'EVICTION', 'COERCIVE_DEMOLITION', 'TRANSITIONAL_STAY']
const STAY_CONDITIONS = ['BUILT_BEFORE_LAW', 'SAFE', 'NO_MEANS', 'NO_RISK'] as const

/**
 * Law 1/2025 measures after a stop order: ordered by the head of service (arts. 6(3), 9, 11, 12, 13(4)); the inspector
 * records demolition costs (art. 10) and disobedience (art. 16). The server checks each article's conditions and dates.
 */
function MeasuresPanel({ c, canOrder, canRecord }: { c: EnforcementCaseView; canOrder: boolean; canRecord: boolean }) {
  const { t, i18n } = useTranslation()
  const [kind, setKind] = useState<MeasureKind>('SITE_SEALING')
  const [reasons, setReasons] = useState('')
  const [options, setOptions] = useState<string[]>([])
  const [until, setUntil] = useState('')
  const [costs, setCosts] = useState('')
  const [disobeyed, setDisobeyed] = useState('')
  const toggle = (o: string) => setOptions((p) => (p.includes(o) ? p.filter((x) => x !== o) : [...p, o]))
  const order = useCaseAction<void>(c.id, () => api.orderMeasure(c.id, kind, reasons, options, until || undefined),
    () => { setReasons(''); setOptions([]); setUntil('') })
  const recordCosts = useCaseAction<string>(c.id, (measureId) => api.demolitionCosts(measureId, Number(costs)), () => setCosts(''))
  const disobedience = useCaseAction<void>(c.id, () => api.recordDisobedience(c.id, disobeyed), () => setDisobeyed(''))
  const date = (d?: string) => formatDate(d, i18n.language)
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('enf.measures')}</CardTitle>
        <CardDescription>Lei 1/2025, art. 6.º(3), 9.º-13.º, 16.º</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        {c.measures.length === 0 && <p className="text-muted-foreground">{t('enf.noMeasures')}</p>}
        {c.measures.map((m) => (
          <div key={m.id} className="rounded-md border p-2">
            <div className="font-medium">{t(`enf.kind.${m.kind}`)}</div>
            <div className="text-xs text-muted-foreground">
              {t('enf.effectiveOn', { date: date(m.effectiveOn) })}{m.dueOn ? ` · ${t('enf.dueOn', { date: date(m.dueOn) })}` : ''}
              {m.options ? ` · ${m.options.split(',').map((o) => t(`enf.opt.${o}`)).join(', ')}` : ''}
            </div>
            <p>{m.reasons}</p>
            {m.kind === 'COERCIVE_DEMOLITION' && (m.costsUsd
              ? <p>{t('enf.costsAre', { amount: formatUsd(m.costsUsd), date: date(m.costsDueOn) })}</p>
              : canRecord && (
                <div className="mt-2 flex flex-wrap items-end gap-2">
                  <div className="grid gap-1"><Label htmlFor={`costs-${m.id}`}>{t('enf.costs')}</Label>
                    <Input id={`costs-${m.id}`} type="number" inputMode="decimal" className="max-w-32" value={costs} onChange={(e) => setCosts(e.target.value)} /></div>
                  <Button size="sm" variant="outline" disabled={!costs || recordCosts.isPending} onClick={() => recordCosts.mutate(m.id)}>{t('enf.recordCosts')}</Button>
                </div>
              ))}
          </div>
        ))}
        {canOrder && (c.status === 'CONFIRMED' || c.status === 'DECIDED') && (
          <div className="grid gap-2 border-t pt-3">
            <Label htmlFor="m-kind">{t('enf.measureKind')}</Label>
            <NativeSelect id="m-kind" value={kind} onChange={(e) => { setKind(e.target.value as MeasureKind); setOptions([]) }}>
              {KINDS.map((k) => <option key={k} value={k}>{t(`enf.kind.${k}`)}</option>)}
            </NativeSelect>
            <p className="text-xs text-muted-foreground">{t(`enf.kindHelp.${kind}`)}</p>
            {kind === 'CESSATION_OF_USE' && ['CUT_UTILITIES', 'SEAL_SPACE'].map((o) => (
              <label key={o} className="flex items-center gap-2"><input type="checkbox" checked={options.includes(o)} onChange={() => toggle(o)} />{t(`enf.opt.${o}`)}</label>
            ))}
            {kind === 'EVICTION' && (
              <label className="flex items-center gap-2"><input type="checkbox" checked={options.includes('IMMINENT_RISK')} onChange={() => toggle('IMMINENT_RISK')} />{t('enf.opt.IMMINENT_RISK')}</label>
            )}
            {kind === 'TRANSITIONAL_STAY' && (
              <>
                {STAY_CONDITIONS.map((o) => (
                  <label key={o} className="flex items-center gap-2"><input type="checkbox" checked={options.includes(o)} onChange={() => toggle(o)} />{t(`enf.opt.${o}`)}</label>
                ))}
                <div className="grid gap-1"><Label htmlFor="m-until">{t('enf.stayUntil')}</Label>
                  <Input id="m-until" type="date" className="max-w-48" value={until} onChange={(e) => setUntil(e.target.value)} /></div>
              </>
            )}
            <Label htmlFor="m-reasons">{t('rev.reason')}</Label>
            <Textarea id="m-reasons" rows={2} value={reasons} onChange={(e) => setReasons(e.target.value)} />
            <div><Button size="sm" disabled={order.isPending}
              onClick={() => (reasons.trim() ? order.mutate() : toast.error(t('rev.reason.need')))}>{t('enf.order')}</Button></div>
          </div>
        )}
        {canRecord && (c.status === 'CONFIRMED' || c.status === 'DECIDED') && (
          <div className="grid gap-2 border-t pt-3">
            <Label htmlFor="m-disobey">{t('enf.disobedience')}</Label>
            <Textarea id="m-disobey" rows={2} value={disobeyed} onChange={(e) => setDisobeyed(e.target.value)} />
            <div><Button size="sm" variant="outline" disabled={disobedience.isPending}
              onClick={() => (disobeyed.trim() ? disobedience.mutate() : toast.error(t('rev.reason.need')))}>{t('enf.recordDisobedience')}</Button></div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}
