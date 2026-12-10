import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Activity, CheckCircle2, ChevronLeft, ChevronRight, Copy, Database, Download, FileArchive, KeyRound, Plus, RefreshCw,
  ShieldCheck, Upload, Users, X, XCircle, type LucideIcon,
} from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Kpi } from '@/components/kpi'
import { EmptyList, ListCard, Segmented, SearchBox, Th } from '@/components/list-toolbar'
import { PageHeader } from '@/components/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Table, TableBody, TableCell, TableHeader, TableRow } from '@/components/ui/table'
import { api, ApiError, type AdminUser, type AuditRow, type Created } from '@/lib/api'
import { formatDate } from '@/lib/format'
import { useBranding } from '@/lib/branding'
import { timelineNote } from '@/lib/timeline'
import { eventNote } from '@/pages/enforcement-pages'
import { cn } from '@/lib/utils'

/**
 * System administration (ADR 0028), for the system-admin role: users and roles (accounts live in Keycloak; this
 * screen drives it through the API), the holiday calendar behind every working-day deadline (art. 54), one audit log,
 * and the system status. The server checks the role and every rule; these screens only show and ask.
 */

const fail = (t: (k: string) => string) => (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic'))
const eyebrow = (t: (k: string) => string) => t('nav.group.admin')

/** Roles grouped the way an administrator thinks about them. */
const ROLE_GROUPS: { key: string; roles: string[] }[] = [
  { key: 'sys.roles.mop', roles: ['mop-technician', 'head-of-service', 'director-general'] },
  { key: 'sys.roles.bodies', roles: ['body-anla', 'body-fire', 'body-edtl', 'body-btl', 'body-civil-protection'] },
  { key: 'sys.roles.public', roles: ['applicant'] },
  { key: 'sys.roles.admin', roles: ['legal-admin', 'system-admin'] },
]

function RolePicker({ value, onChange, idPrefix }: { value: string[]; onChange: (v: string[]) => void; idPrefix: string }) {
  const { t } = useTranslation()
  const toggle = (r: string) => onChange(value.includes(r) ? value.filter((x) => x !== r) : [...value, r])
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      {ROLE_GROUPS.map((g) => (
        <fieldset key={g.key} className="grid gap-2">
          <legend className="mb-1 text-xs font-semibold uppercase tracking-wide text-muted-foreground">{t(g.key)}</legend>
          {g.roles.map((r) => (
            <label key={r} htmlFor={`${idPrefix}-${r}`} className="flex cursor-pointer items-start gap-2.5 text-sm">
              <input id={`${idPrefix}-${r}`} type="checkbox" className="mt-0.5 size-4 accent-[var(--primary)]" checked={value.includes(r)} onChange={() => toggle(r)} />
              <span className="grid leading-tight">
                <span className="font-medium">{t(`role.name.${r}`)}</span>
                <span className="text-xs text-muted-foreground">{t(`role.desc.${r}`)}</span>
              </span>
            </label>
          ))}
        </fieldset>
      ))}
    </div>
  )
}

/** The one time a temporary password is shown. */
function PasswordOnce({ created, onClose }: { created: Created; onClose: () => void }) {
  const { t } = useTranslation()
  const copy = () => { void navigator.clipboard?.writeText(created.temporaryPassword).then(() => toast.success(t('sys.copied'))) }
  return (
    <Card className="border-primary">
      <CardHeader>
        <CardTitle className="flex items-center gap-2"><KeyRound className="size-5 text-primary" aria-hidden />{t('sys.pw.title', { user: created.user.username })}</CardTitle>
        <CardDescription>{t('sys.pw.help')}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-wrap items-center gap-3">
        <code className="rounded-lg border bg-muted px-4 py-2.5 font-mono text-lg tracking-wider" aria-label={t('sys.pw.label')}>{created.temporaryPassword}</code>
        <Button type="button" variant="outline" onClick={copy}><Copy className="size-4" aria-hidden />{t('sys.copy')}</Button>
      </CardContent>
      <CardFooter><Button type="button" onClick={onClose}>{t('sys.pw.done')}</Button></CardFooter>
    </Card>
  )
}

// ---- Users & roles -------------------------------------------------------------------------------------

export function UsersPage() {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [creating, setCreating] = useState(false)
  const [selected, setSelected] = useState<AdminUser>()
  const [shown, setShown] = useState<Created>()
  const size = 25
  const q = useQuery({ queryKey: ['sys-users', search, page], queryFn: () => api.sysUsers(search, page, size) })
  const refresh = () => void qc.invalidateQueries({ queryKey: ['sys-users'] })
  const users = q.data?.users ?? []
  const pages = Math.max(1, Math.ceil((q.data?.total ?? 0) / size))

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={eyebrow(t)} title={t('nav.sys.users')} description={t('sys.users.lead')}
        actions={<Button onClick={() => { setCreating((v) => !v); setSelected(undefined) }} variant={creating ? 'outline' : 'default'} aria-expanded={creating}>
          {creating ? <X className="size-4" aria-hidden /> : <Plus className="size-4" aria-hidden />}{t(creating ? 'web.cancel' : 'sys.users.new')}
        </Button>} />
      {shown && <PasswordOnce created={shown} onClose={() => setShown(undefined)} />}
      {creating && <NewUserForm onCreated={(c) => { setCreating(false); setShown(c); refresh() }} />}
      <div className={cn('grid gap-6', selected && 'xl:grid-cols-[1fr_420px]')}>
        <ListCard
          toolbar={<SearchBox value={search} onChange={(v) => { setSearch(v); setPage(0) }} placeholder={t('sys.users.search')} />}
          footer={<div className="flex items-center justify-between gap-3">
            <span>{t('sys.users.count', { n: q.data?.total ?? 0 })}</span>
            <span className="flex items-center gap-2">
              <Button size="sm" variant="ghost" disabled={page === 0} onClick={() => setPage((p) => p - 1)} aria-label={t('sys.prev')}><ChevronLeft className="size-4" aria-hidden /></Button>
              {t('sys.pageOf', { n: page + 1, total: pages })}
              <Button size="sm" variant="ghost" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)} aria-label={t('sys.next')}><ChevronRight className="size-4" aria-hidden /></Button>
            </span>
          </div>}>
          {q.isError ? <p className="p-6 text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
            : q.isPending ? <p className="p-6 text-sm text-muted-foreground">{t('web.loading')}</p>
            : users.length === 0 ? <EmptyList text={t('queue.noMatch')} /> : (
              <Table>
                <TableHeader className="bg-muted/40">
                  <TableRow className="hover:bg-transparent"><Th>{t('sys.col.user')}</Th><Th>{t('sys.col.roles')}</Th><Th>{t('col.status')}</Th><Th>{t('sys.col.created')}</Th></TableRow>
                </TableHeader>
                <TableBody>
                  {users.map((u) => (
                    <TableRow key={u.id} className={cn('cursor-pointer', selected?.id === u.id && 'bg-accent/60')} onClick={() => { setSelected(u); setCreating(false) }}>
                      <TableCell className="px-4 py-3">
                        <button type="button" className="grid text-left leading-tight" onClick={(e) => { e.stopPropagation(); setSelected(u); setCreating(false) }}>
                          <span className="font-medium text-primary">{[u.firstName, u.lastName].filter(Boolean).join(' ') || u.username}</span>
                          <span className="text-xs text-muted-foreground">{u.username}{u.email ? ` · ${u.email}` : ''}</span>
                        </button>
                      </TableCell>
                      <TableCell className="px-4 py-3">
                        <span className="flex max-w-md flex-wrap gap-1">
                          {u.roles.length === 0 ? <span className="text-xs text-muted-foreground">—</span> : u.roles.map((r) => <Badge key={r} variant="outline">{t(`role.name.${r}`)}</Badge>)}
                        </span>
                      </TableCell>
                      <TableCell className="px-4 py-3">
                        <Badge variant={u.enabled ? 'success' : 'destructive'}>{t(u.enabled ? 'sys.active' : 'sys.disabled')}</Badge>
                      </TableCell>
                      <TableCell className="px-4 py-3 text-xs text-muted-foreground">{u.createdAt ? formatDate(u.createdAt, i18n.language) : '—'}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
        </ListCard>
        {selected && <UserPanel key={selected.id} user={selected} onClose={() => setSelected(undefined)}
          onChanged={(u) => { setSelected(u); refresh() }} onPassword={setShown} />}
      </div>
    </div>
  )
}

function NewUserForm({ onCreated }: { onCreated: (c: Created) => void }) {
  const { t } = useTranslation()
  const [f, setF] = useState({ username: '', firstName: '', lastName: '', email: '' })
  const [roles, setRoles] = useState<string[]>([])
  const create = useMutation({
    mutationFn: () => api.sysCreateUser({ ...f, email: f.email.trim() || undefined, roles }),
    onSuccess: (c) => { toast.success(t('sys.users.created')); onCreated(c) },
    onError: fail(t),
  })
  const field = (k: keyof typeof f, label: string, type = 'text') => (
    <div className="grid gap-1.5"><Label htmlFor={`nu-${k}`}>{label}</Label>
      <Input id={`nu-${k}`} type={type} value={f[k]} onChange={(e) => setF({ ...f, [k]: e.target.value })} autoComplete="off" /></div>
  )
  return (
    <Card>
      <CardHeader><CardTitle>{t('sys.users.new')}</CardTitle><CardDescription>{t('sys.users.newHelp')}</CardDescription></CardHeader>
      <CardContent className="grid gap-6">
        <div className="grid gap-4 sm:grid-cols-2">
          {field('firstName', t('sys.f.first'))}{field('lastName', t('sys.f.last'))}
          {field('username', t('sys.f.username'))}{field('email', t('sys.f.email'), 'email')}
        </div>
        <RolePicker value={roles} onChange={setRoles} idPrefix="nu" />
      </CardContent>
      <CardFooter>
        <Button disabled={create.isPending || !f.username.trim() || !f.firstName.trim() || !f.lastName.trim() || roles.length === 0} onClick={() => create.mutate()}>
          {t('sys.users.create')}
        </Button>
      </CardFooter>
    </Card>
  )
}

function UserPanel({ user, onClose, onChanged, onPassword }: { user: AdminUser; onClose: () => void; onChanged: (u: AdminUser) => void; onPassword: (c: Created) => void }) {
  const { t } = useTranslation()
  const [roles, setRoles] = useState(user.roles)
  const [reason, setReason] = useState('')
  const saveRoles = useMutation({ mutationFn: () => api.sysSetRoles(user.id, roles), onSuccess: (u) => { toast.success(t('sys.saved')); onChanged(u) }, onError: fail(t) })
  const toggle = useMutation({ mutationFn: () => api.sysSetEnabled(user.id, !user.enabled, reason.trim() || undefined),
    onSuccess: (u) => { setReason(''); toast.success(t('sys.saved')); onChanged(u) }, onError: fail(t) })
  const reset = useMutation({ mutationFn: () => api.sysResetPassword(user.id), onSuccess: (c) => onPassword(c), onError: fail(t) })
  const changed = [...roles].sort().join() !== [...user.roles].sort().join()
  return (
    <Card className="content-start">
      <CardHeader className="flex items-start justify-between gap-2">
        <div className="grid gap-1">
          <CardTitle>{[user.firstName, user.lastName].filter(Boolean).join(' ') || user.username}</CardTitle>
          <CardDescription>{user.username}{user.email ? ` · ${user.email}` : ''}</CardDescription>
        </div>
        <Button size="sm" variant="ghost" onClick={onClose} aria-label={t('nav.close')}><X className="size-4" aria-hidden /></Button>
      </CardHeader>
      <CardContent className="grid gap-6">
        <section className="grid gap-3">
          <h3 className="text-sm font-semibold">{t('sys.col.roles')}</h3>
          <RolePicker value={roles} onChange={setRoles} idPrefix={`u-${user.id}`} />
          <div><Button size="sm" disabled={!changed || roles.length === 0 || saveRoles.isPending} onClick={() => saveRoles.mutate()}>{t('sys.saveRoles')}</Button></div>
        </section>
        <section className="grid gap-2 border-t pt-4">
          <h3 className="text-sm font-semibold">{t('sys.password')}</h3>
          <p className="text-xs text-muted-foreground">{t('sys.passwordHelp')}</p>
          <div><Button size="sm" variant="outline" disabled={reset.isPending} onClick={() => reset.mutate()}><KeyRound className="size-4" aria-hidden />{t('sys.resetPassword')}</Button></div>
        </section>
        <section className="grid gap-2 border-t pt-4">
          <h3 className="text-sm font-semibold">{t(user.enabled ? 'sys.disableTitle' : 'sys.enableTitle')}</h3>
          <p className="text-xs text-muted-foreground">{t(user.enabled ? 'sys.disableHelp' : 'sys.enableHelp')}</p>
          {user.enabled && (
            <div className="grid gap-1.5"><Label htmlFor={`dis-${user.id}`}>{t('rev.reason')}</Label>
              <Input id={`dis-${user.id}`} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
          )}
          <div>
            <Button size="sm" variant={user.enabled ? 'destructive' : 'default'} disabled={toggle.isPending || (user.enabled && !reason.trim())} onClick={() => toggle.mutate()}>
              {t(user.enabled ? 'sys.disable' : 'sys.enable')}
            </Button>
          </div>
        </section>
      </CardContent>
    </Card>
  )
}

// ---- Holidays (DL 9/2022 art. 54) -------------------------------------------------------------------------

export function HolidaysPage() {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['sys-holidays'], queryFn: () => api.sysHolidays() })
  const years = [...new Set((q.data ?? []).map((h) => h.day.slice(0, 4)))].sort()
  const thisYear = String(new Date().getFullYear())
  const [year, setYear] = useState<string>()
  const shownYear = year ?? (years.includes(thisYear) ? thisYear : years[years.length - 1])
  const [adding, setAdding] = useState(false)
  const [nh, setNh] = useState({ day: '', name: '', estimated: false, reason: '' })
  const [acting, setActing] = useState<{ day: string; kind: 'confirm' | 'remove' }>()
  const [reason, setReason] = useState('')
  const done = () => { void qc.invalidateQueries({ queryKey: ['sys-holidays'] }); toast.success(t('sys.saved')) }
  const add = useMutation({ mutationFn: () => api.sysAddHoliday(nh), onSuccess: () => { setAdding(false); setNh({ day: '', name: '', estimated: false, reason: '' }); done() }, onError: fail(t) })
  const act = useMutation({
    mutationFn: async () => {
      if (acting!.kind === 'confirm') await api.sysConfirmHoliday(acting!.day, reason)
      else await api.sysRemoveHoliday(acting!.day, reason)
    },
    onSuccess: () => { setActing(undefined); setReason(''); done() }, onError: fail(t),
  })
  const rows = (q.data ?? []).filter((h) => h.day.startsWith(shownYear ?? ''))
  const weekday = (d: string) => new Date(`${d}T00:00:00`).toLocaleDateString(i18n.language === 'tet' ? 'pt' : i18n.language, { weekday: 'long' })

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={eyebrow(t)} title={t('nav.sys.holidays')} description={t('sys.holidays.lead')}
        actions={<Button onClick={() => setAdding((v) => !v)} variant={adding ? 'outline' : 'default'} aria-expanded={adding}>
          {adding ? <X className="size-4" aria-hidden /> : <Plus className="size-4" aria-hidden />}{t(adding ? 'web.cancel' : 'sys.holidays.add')}
        </Button>} />
      {adding && (
        <Card>
          <CardHeader><CardTitle>{t('sys.holidays.add')}</CardTitle><CardDescription>{t('sys.holidays.addHelp')}</CardDescription></CardHeader>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            <div className="grid gap-1.5"><Label htmlFor="h-day">{t('sys.f.date')}</Label><Input id="h-day" type="date" value={nh.day} onChange={(e) => setNh({ ...nh, day: e.target.value })} /></div>
            <div className="grid gap-1.5"><Label htmlFor="h-name">{t('sys.f.holidayName')}</Label><Input id="h-name" value={nh.name} onChange={(e) => setNh({ ...nh, name: e.target.value })} /></div>
            <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="size-4" checked={nh.estimated} onChange={(e) => setNh({ ...nh, estimated: e.target.checked })} />{t('sys.f.estimated')}</label>
            <div className="grid gap-1.5 sm:col-span-2"><Label htmlFor="h-reason">{t('sys.f.source')}</Label><Input id="h-reason" value={nh.reason} onChange={(e) => setNh({ ...nh, reason: e.target.value })} placeholder={t('sys.f.sourceHint')} /></div>
          </CardContent>
          <CardFooter><Button disabled={add.isPending || !nh.day || !nh.name.trim() || !nh.reason.trim()} onClick={() => add.mutate()}>{t('sys.holidays.save')}</Button></CardFooter>
        </Card>
      )}
      <ListCard
        toolbar={years.length > 0 && <Segmented label={t('sys.year')} value={shownYear!} onChange={setYear}
          options={years.map((y) => ({ value: y, label: y, count: (q.data ?? []).filter((h) => h.day.startsWith(y)).length }))} />}
        footer={t('sys.holidays.footer')}>
        {q.isError ? <p className="p-6 text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
          : rows.length === 0 ? <EmptyList text={t('sys.holidays.none')} /> : (
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow className="hover:bg-transparent"><Th>{t('sys.f.date')}</Th><Th>{t('sys.f.holidayName')}</Th><Th>{t('col.status')}</Th><Th>{t('sys.col.actions')}</Th></TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((h) => (
                  <TableRow key={h.day} className={cn(!h.editable && 'text-muted-foreground')}>
                    <TableCell className="px-4 py-3"><span className="font-medium">{formatDate(h.day, i18n.language)}</span><span className="ml-2 text-xs capitalize text-muted-foreground">{weekday(h.day)}</span></TableCell>
                    <TableCell className="px-4 py-3">{h.name}</TableCell>
                    <TableCell className="px-4 py-3"><Badge variant={h.estimated ? 'warning' : 'outline'}>{t(h.estimated ? 'sys.estimated' : 'sys.official')}</Badge></TableCell>
                    <TableCell className="px-4 py-3">
                      {!h.editable ? <span className="text-xs">{t('sys.holidays.past')}</span> : acting?.day === h.day ? (
                        <span className="flex flex-wrap items-center gap-2">
                          <Input aria-label={t('sys.f.source')} placeholder={t('sys.f.source')} value={reason} onChange={(e) => setReason(e.target.value)} className="h-8 w-56" />
                          <Button size="sm" variant={acting.kind === 'remove' ? 'destructive' : 'default'} disabled={!reason.trim() || act.isPending} onClick={() => act.mutate()}>
                            {t(acting.kind === 'remove' ? 'sys.remove' : 'sys.confirm')}
                          </Button>
                          <Button size="sm" variant="ghost" onClick={() => { setActing(undefined); setReason('') }}>{t('web.cancel')}</Button>
                        </span>
                      ) : (
                        <span className="flex gap-2">
                          {h.estimated && <Button size="sm" variant="outline" onClick={() => setActing({ day: h.day, kind: 'confirm' })}>{t('sys.confirm')}</Button>}
                          <Button size="sm" variant="ghost" onClick={() => setActing({ day: h.day, kind: 'remove' })}>{t('sys.remove')}</Button>
                        </span>
                      )}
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

// ---- Audit log -----------------------------------------------------------------------------------------------

type Source = '' | 'CASE' | 'ENFORCEMENT' | 'SETTINGS' | 'ADMIN'
const ROLE_WORDS = new Set(['applicant', 'officer', 'director', 'head', 'body', 'legal', 'admin', 'system'])

function useAuditText() {
  const { t, i18n } = useTranslation()
  return {
    event: (r: AuditRow) => (i18n.exists(r.eventKey) ? t(r.eventKey) : r.eventKey),
    actor: (r: AuditRow) => (ROLE_WORDS.has(r.actor) ? t(`actor.${r.actor}`) : r.actor),
    /** Notes that carry codes (offence, party, role) are shown in words, like on the case pages; free text stays. */
    note: (r: AuditRow) => {
      if (!r.note) return ''
      if (r.source === 'ENFORCEMENT') return eventNote(r.eventKey, r.note, t)
      if (r.source === 'CASE') return timelineNote(r.eventKey, r.note, t) ?? r.note
      if (r.source === 'ADMIN') return r.note.replace(/[a-z]+(?:-[a-z]+)+|applicant/g, (m) => (i18n.exists(`role.name.${m}`) ? t(`role.name.${m}`) : m))
      return r.note
    },
    source: (s: string) => t(`sys.src.${s}`),
    when: (iso: string) => new Date(iso).toLocaleString(i18n.language === 'tet' ? 'pt' : i18n.language, { timeZone: 'Asia/Dili', dateStyle: 'medium', timeStyle: 'short' }),
  }
}

export function AuditPage() {
  const { t } = useTranslation()
  const text = useAuditText()
  const [source, setSource] = useState<Source>('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const size = 50
  const filters = { source, from, to, q: search }
  const q = useQuery({ queryKey: ['sys-audit', filters, page], queryFn: () => api.sysAudit(filters, page, size) })
  const pages = Math.max(1, Math.ceil((q.data?.total ?? 0) / size))
  const exportCsv = async () => {
    try {
      const all = await api.sysAudit(filters, 0, 1000)
      const esc = (v: string | undefined) => `"${(v ?? '').replace(/"/g, '""')}"`
      const head = [t('sys.col.when'), t('sys.col.source'), t('sys.col.ref'), t('sys.col.event'), t('sys.col.actor'), t('sys.col.note'), t('sys.col.article')]
      const lines = all.rows.map((r) => [text.when(r.at), text.source(r.source), r.reference, text.event(r), text.actor(r), text.note(r), r.article].map(esc).join(','))
      const blob = new Blob(['﻿' + [head.map(esc).join(','), ...lines].join('\r\n')], { type: 'text/csv;charset=utf-8' })
      const a = document.createElement('a')
      a.href = URL.createObjectURL(blob)
      a.download = `e-lisensa-audit-${new Date().toISOString().slice(0, 10)}.csv`
      a.click()
      URL.revokeObjectURL(a.href)
      if (all.total > all.rows.length) toast.message(t('sys.audit.exportCapped', { n: all.rows.length, total: all.total }))
    } catch (e) {
      fail(t)(e as Error)
    }
  }
  const reset = (f: () => void) => { f(); setPage(0) }

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={eyebrow(t)} title={t('nav.sys.audit')} description={t('sys.audit.lead')}
        actions={<Button variant="outline" onClick={() => void exportCsv()}><Download className="size-4" aria-hidden />{t('sys.audit.export')}</Button>} />
      <ListCard
        toolbar={<>
          <Segmented label={t('sys.col.source')} value={source} onChange={(v) => reset(() => setSource(v))} options={[
            { value: '', label: t('queue.f.all') }, { value: 'CASE', label: t('sys.src.CASE') }, { value: 'ENFORCEMENT', label: t('sys.src.ENFORCEMENT') },
            { value: 'SETTINGS', label: t('sys.src.SETTINGS') }, { value: 'ADMIN', label: t('sys.src.ADMIN') },
          ]} />
          <div className="flex items-center gap-2">
            <Label htmlFor="a-from" className="text-xs text-muted-foreground">{t('sys.from')}</Label>
            <Input id="a-from" type="date" value={from} onChange={(e) => reset(() => setFrom(e.target.value))} className="h-9 w-40" />
            <Label htmlFor="a-to" className="text-xs text-muted-foreground">{t('sys.to')}</Label>
            <Input id="a-to" type="date" value={to} onChange={(e) => reset(() => setTo(e.target.value))} className="h-9 w-40" />
          </div>
          <SearchBox value={search} onChange={(v) => reset(() => setSearch(v))} placeholder={t('sys.audit.search')} />
        </>}
        footer={<div className="flex items-center justify-between gap-3">
          <span>{t('sys.audit.count', { n: q.data?.total ?? 0 })}</span>
          <span className="flex items-center gap-2">
            <Button size="sm" variant="ghost" disabled={page === 0} onClick={() => setPage((p) => p - 1)} aria-label={t('sys.prev')}><ChevronLeft className="size-4" aria-hidden /></Button>
            {t('sys.pageOf', { n: page + 1, total: pages })}
            <Button size="sm" variant="ghost" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)} aria-label={t('sys.next')}><ChevronRight className="size-4" aria-hidden /></Button>
          </span>
        </div>}>
        {q.isError ? <p className="p-6 text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
          : q.isPending ? <p className="p-6 text-sm text-muted-foreground">{t('web.loading')}</p>
          : q.data.rows.length === 0 ? <EmptyList text={t('queue.noMatch')} /> : (
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow className="hover:bg-transparent"><Th>{t('sys.col.when')}</Th><Th>{t('sys.col.source')}</Th><Th>{t('sys.col.ref')}</Th><Th>{t('sys.col.event')}</Th><Th>{t('sys.col.actor')}</Th><Th>{t('sys.col.note')}</Th></TableRow>
              </TableHeader>
              <TableBody>
                {q.data.rows.map((r, i) => (
                  <TableRow key={`${r.at}-${i}`}>
                    <TableCell className="px-4 py-3 text-xs text-muted-foreground">{text.when(r.at)}</TableCell>
                    <TableCell className="px-4 py-3"><Badge variant="outline">{text.source(r.source)}</Badge></TableCell>
                    <TableCell className="px-4 py-3 font-mono text-xs">{r.reference}</TableCell>
                    <TableCell className="px-4 py-3"><span className="font-medium">{text.event(r)}</span>{r.article && <span className="block text-xs text-muted-foreground">{r.article}</span>}</TableCell>
                    <TableCell className="px-4 py-3">{text.actor(r)}</TableCell>
                    <TableCell className="max-w-80 whitespace-normal px-4 py-3 text-xs text-muted-foreground">{text.note(r)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
      </ListCard>
    </div>
  )
}

// ---- General settings (ADR 0031) ---------------------------------------------------------------------------

export function SettingsPage() {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const b = useBranding()
  const q = useQuery({ queryKey: ['branding'], queryFn: () => api.branding() })
  const [f, setF] = useState<{ appName: string; orgLine: string; supportEmail: string; supportPhone: string }>()
  const form = f ?? (q.data ? { appName: q.data.appName, orgLine: q.data.orgLine ?? '', supportEmail: q.data.supportEmail ?? '', supportPhone: q.data.supportPhone ?? '' } : undefined)
  const done = (msg: string) => { void qc.invalidateQueries({ queryKey: ['branding'] }); toast.success(t(msg)) }
  const save = useMutation({ mutationFn: () => api.sysUpdateBranding({ appName: form!.appName, orgLine: form!.orgLine || undefined,
    supportEmail: form!.supportEmail || undefined, supportPhone: form!.supportPhone || undefined }), onSuccess: () => { setF(undefined); done('sys.saved') }, onError: fail(t) })
  const upload = useMutation({ mutationFn: (file: File) => api.sysUploadLogo(file), onSuccess: () => done('sys.settings.logoSaved'), onError: fail(t) })
  const reset = useMutation({ mutationFn: () => api.sysResetLogo(), onSuccess: () => done('sys.settings.logoReset'), onError: fail(t) })
  const field = (k: 'appName' | 'orgLine' | 'supportEmail' | 'supportPhone', type = 'text', hint?: string) => (
    <div className="grid gap-1.5">
      <Label htmlFor={`s-${k}`}>{t(`sys.settings.${k}`)}</Label>
      <Input id={`s-${k}`} type={type} value={form?.[k] ?? ''} onChange={(e) => setF({ ...form!, [k]: e.target.value })} />
      {hint && <span className="text-xs text-muted-foreground">{hint}</span>}
    </div>
  )
  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={eyebrow(t)} title={t('nav.sys.settings')} description={t('sys.settings.lead')} />
      <div className="grid gap-6 xl:grid-cols-[1fr_380px]">
        <Card>
          <CardHeader><CardTitle>{t('sys.settings.identity')}</CardTitle><CardDescription>{t('sys.settings.identityHelp')}</CardDescription></CardHeader>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            {field('appName')}
            {field('orgLine', 'text', t('sys.settings.orgLineHint'))}
            {field('supportEmail', 'email')}
            {field('supportPhone', 'tel')}
          </CardContent>
          <CardFooter><Button disabled={!f || save.isPending || !form?.appName.trim()} onClick={() => save.mutate()}>{t('sys.settings.save')}</Button></CardFooter>
        </Card>
        <Card>
          <CardHeader><CardTitle>{t('sys.settings.logo')}</CardTitle><CardDescription>{t('sys.settings.logoHelp')}</CardDescription></CardHeader>
          <CardContent className="grid gap-4">
            <div className="flex items-center gap-4 rounded-xl bg-sidebar p-4 text-sidebar-foreground">
              <img src={b.logoUrl} alt={t('sys.settings.logo')} className="size-16 rounded-full object-contain" />
              <span className="grid leading-tight"><span className="text-lg font-semibold">{b.appName}</span><span className="text-xs uppercase tracking-wider text-sidebar-muted">{b.orgLine}</span></span>
            </div>
            <span className="text-xs text-muted-foreground">{t(b.customLogo ? 'sys.settings.custom' : 'sys.settings.default')}</span>
          </CardContent>
          <CardFooter className="flex flex-wrap gap-2">
            <label className="inline-flex h-9 cursor-pointer items-center gap-2 rounded-md bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90 focus-within:ring-2 focus-within:ring-ring">
              <Upload className="size-4" aria-hidden />{t('sys.settings.upload')}
              <input type="file" accept="image/png,image/jpeg" className="sr-only" disabled={upload.isPending}
                onChange={(e) => { const file = e.target.files?.[0]; if (file) upload.mutate(file); e.target.value = '' }} />
            </label>
            {b.customLogo && <Button variant="outline" disabled={reset.isPending} onClick={() => reset.mutate()}>{t('sys.settings.resetLogo')}</Button>}
          </CardFooter>
        </Card>
      </div>
    </div>
  )
}

// ---- System status ---------------------------------------------------------------------------------------

const CHECK_ICON: Record<string, LucideIcon> = { database: Database, files: FileArchive, antivirus: ShieldCheck, identity: Users }

export function StatusPage() {
  const { t, i18n } = useTranslation()
  const q = useQuery({ queryKey: ['sys-status'], queryFn: () => api.sysStatus(), refetchInterval: 30_000 })
  const s = q.data
  const allOk = s?.checks.every((c) => c.ok)
  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={eyebrow(t)} title={t('nav.sys.status')} description={t('sys.status.lead')}
        actions={<Button variant="outline" onClick={() => void q.refetch()} disabled={q.isFetching}><RefreshCw className={cn('size-4', q.isFetching && 'animate-spin')} aria-hidden />{t('sys.refresh')}</Button>} />
      {q.isError && <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>}
      {s && (
        <>
          <Card className={cn('gap-0 py-0', allOk ? 'border-success/40' : 'border-destructive/50')}>
            <div className="flex flex-wrap items-center gap-4 p-5">
              <span className={cn('grid size-12 place-items-center rounded-xl', allOk ? 'bg-success/15 text-success' : 'bg-destructive/10 text-destructive')}>
                {allOk ? <CheckCircle2 className="size-6" aria-hidden /> : <XCircle className="size-6" aria-hidden />}
              </span>
              <div className="grid">
                <span className="text-lg font-semibold">{t(allOk ? 'sys.status.allOk' : 'sys.status.problem')}</span>
                <span className="text-sm text-muted-foreground">{t('sys.status.meta', { version: s.version, time: new Date(s.serverTime).toLocaleString(i18n.language === 'tet' ? 'pt' : i18n.language, { timeZone: 'Asia/Dili', dateStyle: 'medium', timeStyle: 'medium' }) })}</span>
              </div>
            </div>
          </Card>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            {s.checks.map((c) => {
              const Icon = CHECK_ICON[c.name] ?? Activity
              return (
                <Card key={c.name} className="gap-0 py-0">
                  <div className="flex items-center gap-4 p-4">
                    <span className="grid size-10 place-items-center rounded-lg bg-muted text-muted-foreground"><Icon className="size-5" aria-hidden /></span>
                    <div className="grid min-w-0">
                      <span className="text-sm font-medium">{t(`sys.check.${c.name}`)}</span>
                      <span className={cn('inline-flex items-center gap-1 text-xs font-medium', c.ok ? 'text-success' : 'text-destructive')}>
                        {c.ok ? <CheckCircle2 className="size-3.5" aria-hidden /> : <XCircle className="size-3.5" aria-hidden />}{t(c.ok ? 'sys.ok' : 'sys.down')}
                      </span>
                    </div>
                  </div>
                </Card>
              )
            })}
          </div>
          <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">
            <Kpi label={t('sys.status.outbox')} value={s.outboxPending ?? 0} icon={Activity} tone="muted" />
            <Kpi label={t('sys.status.failedJobs')} value={s.failedJobs ?? 0} icon={XCircle} tone="danger" />
            <Kpi label={t('sys.status.applications')} value={s.applications ?? 0} icon={FileArchive} tone="neutral" />
            <Kpi label={t('sys.status.enforcement')} value={s.enforcementCases ?? 0} icon={ShieldCheck} tone="neutral" />
          </div>
          <p className="text-xs text-muted-foreground">{t('sys.status.outboxHelp')}</p>
        </>
      )}
    </div>
  )
}
