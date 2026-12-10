import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Camera, Check, LocateFixed, MapPin, Minus, Trash2, X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, NativeSelect, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, OFFENCES, type AgendaItem, type CheckResult, type Offence, type VisitView } from '@/lib/api'
import { formatDate } from '@/lib/format'
import { withCache } from '@/lib/offline-cache'
import { discardVisit, queueVisit, useOutbox, type QueuedVisit } from '@/lib/outbox'
import { useSession } from '@/lib/session'
import { cn } from '@/lib/utils'
import { PageHeader } from '@/components/page-header'

/**
 * Inspector screens (Sprint 10, ADR 0019): the day's agenda and the site-visit report, used on a phone on site.
 * Works in progress (DL 9/2022 art. 37), final inspections (arts. 38-39) and enforcement (Law 1/2025 art. 4).
 * The server checks the role, the checklist, the time and the location; photos lose their EXIF on the server.
 * Saving uses the phone's own ids (PUT), so pressing Save again after a lost connection stores everything once.
 */

const KIND_TONE: Record<AgendaItem['kind'], 'warning' | 'outline' | 'destructive'> = {
  INSPECTION: 'warning', WORKS: 'outline', ENFORCEMENT: 'destructive',
}

function whatLabel(i: Pick<AgendaItem, 'kind' | 'what'>, t: (k: string) => string) {
  return i.kind === 'ENFORCEMENT' ? t(`enf.offence.${i.what}`) : t(`work.${i.what}`)
}

/** Where to read the case after a visit (staff pages). */
function casePath(v: { applicationId?: string; enforcementCaseId?: string }) {
  if (v.enforcementCaseId) return `/enforcement/${v.enforcementCaseId}`
  if (v.applicationId) return `/officer/applications/${v.applicationId}`
  return '/inspector'
}

export function InspectorAgendaPage() {
  const { t, i18n } = useTranslation()
  const outbox = useOutbox() // the shell (OutboxSync) sends and tells the user; this page lists what waits
  const q = useQuery({ queryKey: ['agenda'], queryFn: () => withCache('agenda', () => api.agenda()), refetchInterval: 60_000, networkMode: 'always' })
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  return (
    <div className="mx-auto grid max-w-3xl gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.visits')} description={t('visit.lead')}
        actions={<Button asChild variant="outline"><Link to="/inspector/visit">{t('visit.other')}</Link></Button>} />
      <OutboxCard items={outbox.items} send={() => void outbox.send()} />
      {!q.data && <p className="text-sm text-muted-foreground">{t('web.loading')}</p>}
      {q.data?.length === 0 && <p className="text-sm text-muted-foreground">{t('visit.none')}</p>}
      <ul className="grid gap-2">
        {q.data?.map((i) => {
          const to = i.enforcementCaseId ? `/inspector/visit?case=${i.enforcementCaseId}` : `/inspector/visit?application=${i.applicationId}`
          return (
            <li key={`${i.kind}-${i.enforcementCaseId ?? i.applicationId}`}>
              <Card className="py-4">
                <CardContent className="flex flex-wrap items-center justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-medium">{i.reference}</span>
                      <Badge variant={KIND_TONE[i.kind]}>{t(`visit.kind.${i.kind}`)}</Badge>
                    </div>
                    <div className="text-sm text-muted-foreground">
                      {i.parcelCadastralId} · {whatLabel(i, t)}
                      {i.date && <> · {t(`visit.date.${i.kind}`, { date: formatDate(i.date, i18n.language) })}</>}
                    </div>
                  </div>
                  <Button asChild size="lg" className="min-h-11"><Link to={to}>{t('visit.record')}</Link></Button>
                </CardContent>
              </Card>
            </li>
          )
        })}
      </ul>
    </div>
  )
}

/** Visits kept on this phone until they could be sent (no signal on site). */
function OutboxCard({ items, send }: { items: QueuedVisit[]; send: () => void }) {
  const { t } = useTranslation()
  if (items.length === 0) return null
  const waiting = items.filter((i) => !i.error)
  return (
    <Card className="border-warning">
      <CardHeader>
        <CardTitle>{t('visit.outbox', { n: items.length })}</CardTitle>
        <CardDescription>{t('visit.outboxHelp')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-2 text-sm">
        {items.map((i) => (
          <div key={i.id} className="flex flex-wrap items-center justify-between gap-2 rounded-md border p-2">
            <span>
              {new Date(i.queuedAt).toLocaleString(undefined, { timeZone: 'Asia/Dili', dateStyle: 'medium', timeStyle: 'short' })}
              {' · '}{t('visit.photoCount', { n: i.photos.length })}
              {i.error && <span className="ml-2 text-destructive">{t(i.error)}</span>}
            </span>
            {i.error && (
              <Button type="button" variant="outline" size="sm" onClick={() => void discardVisit(i.id)}>{t('visit.discard')}</Button>
            )}
          </div>
        ))}
      </CardContent>
      {waiting.length > 0 && <CardFooter><Button type="button" className="min-h-11" onClick={send}>{t('visit.sendNow')}</Button></CardFooter>}
    </Card>
  )
}

type Spot = { latitude: number; longitude: number; accuracyM: number }
type PhotoDraft = { id: string; file: File; url: string; sent: boolean }

/** The phone's location, asked only when the inspector presses the button (privacy; nothing tracked in the background). */
function useLocation() {
  const [spot, setSpot] = useState<Spot>()
  const [state, setState] = useState<'idle' | 'busy' | 'denied' | 'none'>('idle')
  const locate = () => {
    if (!('geolocation' in navigator)) { setState('none'); return }
    setState('busy')
    navigator.geolocation.getCurrentPosition(
      (p) => {
        setSpot({ latitude: +p.coords.latitude.toFixed(6), longitude: +p.coords.longitude.toFixed(6), accuracyM: Math.round(p.coords.accuracy) })
        setState('idle')
      },
      (e) => setState(e.code === e.PERMISSION_DENIED ? 'denied' : 'none'),
      { enableHighAccuracy: true, timeout: 20_000, maximumAge: 60_000 },
    )
  }
  return { spot, state, locate }
}

const RESULTS: { value: CheckResult; icon: typeof Check; tone: string }[] = [
  { value: 'OK', icon: Check, tone: 'peer-checked:border-success peer-checked:bg-success/15' },
  { value: 'NOT_OK', icon: X, tone: 'peer-checked:border-destructive peer-checked:bg-destructive/10' },
  { value: 'NA', icon: Minus, tone: 'peer-checked:border-primary peer-checked:bg-accent' },
]

export function VisitPage() {
  const { t, i18n } = useTranslation()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const [params] = useSearchParams()
  const applicationId = params.get('application') ?? undefined
  const enforcementCaseId = params.get('case') ?? undefined
  const agenda = useQuery({ queryKey: ['agenda'], queryFn: () => withCache('agenda', () => api.agenda()), networkMode: 'always' })
  const items = useQuery({ queryKey: ['visit-checklist'], queryFn: () => withCache('checklist', () => api.visitChecklist()), staleTime: Infinity, networkMode: 'always' })
  const target = agenda.data?.find((i) => (enforcementCaseId ? i.enforcementCaseId === enforcementCaseId : i.applicationId === applicationId && i.kind !== 'ENFORCEMENT'))

  // The phone's ids, kept while the page is open: a second Save resends the same visit and photos.
  const [visitId] = useState(() => crypto.randomUUID())
  const visitedAt = useRef<string>(undefined)
  const { spot, state: locState, locate } = useLocation()
  const [checks, setChecks] = useState<Record<string, CheckResult>>({})
  const [notes, setNotes] = useState('')
  const [parcel, setParcel] = useState('')
  const [photos, setPhotos] = useState<PhotoDraft[]>([])
  const [stop, setStop] = useState(false)
  const [stopLocation, setStopLocation] = useState('')
  const [finding, setFinding] = useState<Offence>('NO_LICENCE')
  const [description, setDescription] = useState('')
  const [saved, setSaved] = useState<VisitView>()

  // Free the photo previews when the page closes (the ref sees the latest list).
  const latest = useRef(photos)
  latest.current = photos
  useEffect(() => () => latest.current.forEach((p) => URL.revokeObjectURL(p.url)), [])

  const addPhotos = (files: FileList | null) => {
    if (!files) return
    // Copy now: the FileList is live and empties when the input is cleared for the next photo.
    const added = Array.from(files).map((file) => ({ id: crypto.randomUUID(), file, url: URL.createObjectURL(file), sent: false }))
    setPhotos((ps) => [...ps, ...added])
  }
  const removePhoto = (id: string) => setPhotos((ps) => {
    const p = ps.find((x) => x.id === id)
    if (p) URL.revokeObjectURL(p.url)
    return ps.filter((x) => x.id !== id)
  })

  const save = useMutation({
    networkMode: 'always', // offline is the case we handle here (the default would pause the mutation until online)
    mutationFn: async (): Promise<VisitView | 'queued'> => {
      visitedAt.current ??= new Date().toISOString()
      const request = {
        applicationId, enforcementCaseId,
        parcelCadastralId: applicationId || enforcementCaseId ? undefined : parcel.trim(),
        visitedAt: visitedAt.current,
        ...(spot ?? {}),
        checklist: checks,
        notes: notes.trim() || undefined,
        stopOrder: stop && !enforcementCaseId ? { location: stopLocation.trim(), finding, description: description.trim() } : undefined,
      }
      try {
        const v = saved ?? await api.saveVisit(visitId, request)
        setSaved(v)
        for (const p of photos) {
          if (p.sent) continue
          await api.saveVisitPhoto(v.id, p.id, p.file, spot)
          setPhotos((ps) => ps.map((x) => (x.id === p.id ? { ...x, sent: true } : x)))
        }
        return v
      } catch (e) {
        if (!(e instanceof ApiError) || e.status !== 0) throw e
        // No signal: keep it on the phone (ADR 0022); it is sent by itself when the network is back.
        const queued: QueuedVisit = {
          id: visitId, request, queuedAt: new Date().toISOString(),
          photos: photos.filter((p) => !p.sent).map((p) => ({ id: p.id, file: p.file, latitude: spot?.latitude, longitude: spot?.longitude })),
        }
        await queueVisit(queued)
        return 'queued'
      }
    },
    onSuccess: (v) => {
      if (v === 'queued') {
        toast.success(t('visit.queued'))
        navigate('/inspector')
        return
      }
      void qc.invalidateQueries({ queryKey: ['visits'] })
      void qc.invalidateQueries({ queryKey: ['agenda'] })
      void qc.invalidateQueries({ queryKey: ['enforcement'] }) // a visit is noted in the case history
      void qc.invalidateQueries({ queryKey: ['enforcement-list'] })
      toast.success(t(v.enforcementCaseId && !enforcementCaseId ? 'visit.savedStop' : 'visit.saved', { ref: v.enforcementReference ?? '' }))
      navigate(casePath(v))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })

  const answered = Object.keys(checks).length
  const stopIncomplete = stop && (!stopLocation.trim() || !description.trim())
  const free = !applicationId && !enforcementCaseId

  return (
    <div className="mx-auto grid max-w-2xl gap-6">
      <div>
        <Link to="/inspector" className="text-sm underline-offset-4 hover:underline">← {t('nav.visits')}</Link>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight">{t('visit.title')}</h1>
        {target && (
          <p className="text-sm text-muted-foreground">
            {target.reference} · {target.parcelCadastralId} · {whatLabel(target, t)}
            {target.date && <> · {t(`visit.date.${target.kind}`, { date: formatDate(target.date, i18n.language) })}</>}
          </p>
        )}
        {free && <p className="text-sm text-muted-foreground">{t('visit.freeHelp')}</p>}
      </div>

      {free && (
        <Card>
          <CardContent className="grid gap-2">
            <Label htmlFor="visit-parcel">{t('f.cadastral')}</Label>
            <Input id="visit-parcel" value={parcel} onChange={(e) => setParcel(e.target.value.toUpperCase())} placeholder="DIL-DAL-01234"
              autoCapitalize="characters" inputMode="text" className="min-h-11" />
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle>{t('visit.where')}</CardTitle>
          <CardDescription>{t('visit.whereHelp')}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-2">
          <Button type="button" variant="outline" className="min-h-11 justify-self-start" onClick={locate} disabled={locState === 'busy'}>
            <LocateFixed className="size-4" aria-hidden />{t(locState === 'busy' ? 'visit.locating' : spot ? 'visit.relocate' : 'visit.locate')}
          </Button>
          <p className="text-sm" aria-live="polite">
            {spot && <span className="inline-flex items-center gap-1"><MapPin className="size-4 text-primary" aria-hidden />
              {spot.latitude.toFixed(5)}, {spot.longitude.toFixed(5)} · {t('visit.accuracy', { m: spot.accuracyM })}</span>}
            {!spot && locState === 'denied' && <span className="text-warning-strong">{t('visit.locDenied')}</span>}
            {!spot && locState === 'none' && <span className="text-warning-strong">{t('visit.locNone')}</span>}
          </p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>{t('visit.checklist')}</CardTitle>
          <CardDescription>{t('visit.checklistHelp', { n: answered, total: items.data?.length ?? 0 })}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-4">
          {items.data?.map((item) => (
            <fieldset key={item} className="grid gap-2">
              <legend className="mb-1 text-sm font-medium">{t(`visit.check.${item}`)}</legend>
              <div className="grid grid-cols-3 gap-2">
                {RESULTS.map(({ value, icon: Icon, tone }) => (
                  <label key={value} className="cursor-pointer">
                    <input type="radio" className="peer sr-only" name={`check-${item}`} value={value}
                      checked={checks[item] === value} onChange={() => setChecks((c) => ({ ...c, [item]: value }))} />
                    <span className={cn('flex min-h-11 items-center justify-center gap-1.5 rounded-md border px-2 text-sm transition-colors hover:bg-muted peer-focus-visible:ring-2 peer-focus-visible:ring-ring', tone)}>
                      <Icon className="size-4" aria-hidden />{t(`visit.result.${value}`)}
                    </span>
                  </label>
                ))}
              </div>
            </fieldset>
          ))}
          <div className="grid gap-2">
            <Label htmlFor="visit-notes">{t('visit.notes')}</Label>
            <Textarea id="visit-notes" value={notes} onChange={(e) => setNotes(e.target.value)} placeholder={t('visit.notesHint')} />
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>{t('visit.photos')}</CardTitle>
          <CardDescription>{t('visit.photosHelp')}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-3">
          <label className="inline-flex min-h-11 cursor-pointer items-center gap-2 justify-self-start rounded-md border px-4 text-sm font-medium hover:bg-muted focus-within:ring-2 focus-within:ring-ring">
            <Camera className="size-4" aria-hidden />{t('visit.addPhoto')}
            <input type="file" accept="image/jpeg,image/png" capture="environment" multiple className="sr-only"
              onChange={(e) => { addPhotos(e.target.files); e.target.value = '' }} />
          </label>
          {photos.length > 0 && (
            <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4">
              {photos.map((p, n) => (
                <li key={p.id} className="relative">
                  <img src={p.url} alt={t('visit.photoN', { n: n + 1 })} className="aspect-square w-full rounded-md border object-cover" />
                  {p.sent ? (
                    <span className="absolute right-1 top-1 rounded-full bg-success p-1 text-white" title={t('visit.sent')}><Check className="size-3" aria-hidden /></span>
                  ) : (
                    <button type="button" onClick={() => removePhoto(p.id)} aria-label={t('visit.removePhoto', { n: n + 1 })}
                      className="absolute right-1 top-1 grid size-8 place-items-center rounded-full bg-background/90 shadow hover:bg-background">
                      <Trash2 className="size-4" aria-hidden />
                    </button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>

      {!enforcementCaseId && (
        <Card className={stop ? 'border-destructive' : undefined}>
          <CardHeader>
            <label className="flex cursor-pointer items-start gap-3">
              <input type="checkbox" className="mt-1 size-5 accent-[var(--destructive)]" checked={stop} onChange={(e) => setStop(e.target.checked)} />
              <span>
                <span className="block font-semibold">{t('visit.stop')}</span>
                <span className="block text-sm text-muted-foreground">{t('visit.stopHelp')}</span>
              </span>
            </label>
          </CardHeader>
          {stop && (
            <CardContent className="grid gap-3">
              <div className="grid gap-2">
                <Label htmlFor="stop-location">{t('enf.location')}</Label>
                <Input id="stop-location" value={stopLocation} onChange={(e) => setStopLocation(e.target.value)} className="min-h-11" />
              </div>
              <div className="grid gap-2">
                <Label htmlFor="stop-finding">{t('enf.finding')}</Label>
                <NativeSelect id="stop-finding" value={finding} onChange={(e) => setFinding(e.target.value as Offence)} className="min-h-11">
                  {OFFENCES.map((o) => <option key={o} value={o}>{t(`enf.offence.${o}`)}</option>)}
                </NativeSelect>
              </div>
              <div className="grid gap-2">
                <Label htmlFor="stop-description">{t('enf.description')}</Label>
                <Textarea id="stop-description" value={description} onChange={(e) => setDescription(e.target.value)} />
              </div>
            </CardContent>
          )}
        </Card>
      )}

      <Card>
        <CardFooter className="flex flex-wrap items-center gap-3">
          <Button size="lg" className="min-h-11" disabled={save.isPending || stopIncomplete || (free && !parcel.trim())} onClick={() => save.mutate()}>
            {t(save.isPending ? 'visit.saving' : saved ? 'visit.retry' : 'visit.save')}
          </Button>
          <span className="text-xs text-muted-foreground">{t(saved ? 'visit.retryHelp' : 'visit.saveHelp')}</span>
        </CardFooter>
      </Card>
    </div>
  )
}

/** Site visits on a licence or enforcement case: MOP staff only (the server checks; never on public pages, rule 6). */
export function SiteVisitsPanel({ applicationId, enforcementCaseId }: { applicationId?: string; enforcementCaseId?: string }) {
  const { t, i18n } = useTranslation()
  const { isTechnician } = useSession()
  const id = (enforcementCaseId ?? applicationId)!
  const q = useQuery({
    queryKey: ['visits', id],
    queryFn: () => (enforcementCaseId ? api.visitsForEnforcement(id) : api.visitsForApplication(id)),
  })
  const recordTo = enforcementCaseId ? `/inspector/visit?case=${enforcementCaseId}` : `/inspector/visit?application=${applicationId}`
  return (
    <Card>
      <CardHeader className="flex flex-wrap items-start justify-between gap-2">
        <div className="grid gap-1.5">
          <CardTitle>{t('visit.panel')}</CardTitle>
          <CardDescription>{t('visit.panelHelp')}</CardDescription>
        </div>
        {isTechnician && <Button asChild variant="outline" size="sm"><Link to={recordTo}>{t('visit.record')}</Link></Button>}
      </CardHeader>
      <CardContent className="grid gap-4">
        {q.isError && <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>}
        {q.data?.length === 0 && <p className="text-sm text-muted-foreground">{t('visit.noneYet')}</p>}
        {q.data?.map((v) => (
          <article key={v.id} className="grid gap-2 rounded-md border p-3">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
              <span className="font-medium">{formatDate(v.visitedAt, i18n.language)} {new Date(v.visitedAt).toLocaleTimeString(i18n.language, { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Dili' })}</span>
              {v.mine && <Badge variant="outline">{t('visit.byYou')}</Badge>}
              {v.latitude != null && v.longitude != null && (
                <span className="inline-flex items-center gap-1 text-muted-foreground"><MapPin className="size-3.5" aria-hidden />
                  {Number(v.latitude).toFixed(5)}, {Number(v.longitude).toFixed(5)}{v.accuracyM != null && ` · ${t('visit.accuracy', { m: v.accuracyM })}`}</span>
              )}
              {v.enforcementReference && !enforcementCaseId && (
                <Link to={`/enforcement/${v.enforcementCaseId}`} className="text-destructive underline-offset-4 hover:underline">{t('visit.stopRef', { ref: v.enforcementReference })}</Link>
              )}
            </div>
            {Object.keys(v.checklist).length > 0 && (
              <ul className="flex flex-wrap gap-1.5 text-xs">
                {Object.entries(v.checklist).map(([k, r]) => {
                  const Icon = r === 'OK' ? Check : r === 'NOT_OK' ? X : Minus
                  return (
                    <li key={k} className={cn('inline-flex items-center gap-1 rounded-md border px-2 py-1',
                      r === 'OK' && 'border-success/50 text-success', r === 'NOT_OK' && 'border-destructive/50 text-destructive')}>
                      <Icon className="size-3.5" aria-hidden />{t(`visit.check.${k}`)}: {t(`visit.result.${r}`)}
                    </li>
                  )
                })}
              </ul>
            )}
            {v.notes && <p className="text-sm">{v.notes}</p>}
            {v.photos.length > 0 && (
              <ul className="grid grid-cols-4 gap-2 sm:grid-cols-6">
                {v.photos.map((p, n) => (
                  <li key={p.id}>
                    <a href={api.visitPhotoUrl(p.id)} target="_blank" rel="noreferrer">
                      <img src={api.visitPhotoUrl(p.id)} alt={t('visit.photoN', { n: n + 1 })} loading="lazy" className="aspect-square w-full rounded-md border object-cover" />
                    </a>
                  </li>
                ))}
              </ul>
            )}
          </article>
        ))}
      </CardContent>
    </Card>
  )
}
