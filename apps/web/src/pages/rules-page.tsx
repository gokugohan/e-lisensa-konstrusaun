import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, CONSULTATION_BODIES, type RuleSet } from '@/lib/api'
import { formatDate } from '@/lib/format'
import { PageHeader } from '@/components/page-header'

/** One setting: the question number for MOP, its article and the control. */
function Setting({ q, article, title, children }: { q: number; article: string; title: string; children: React.ReactNode }) {
  return (
    // The divider sits on a wrapper: on the fieldset itself the browser draws it through the legend.
    <div className="border-t pt-4 first:border-t-0 first:pt-0">
      <fieldset className="grid gap-2">
        <legend className="text-sm font-semibold">{q}. {title}</legend>
        <p className="text-xs text-muted-foreground">DL 9/2022, {article}</p>
        {children}
      </fieldset>
    </div>
  )
}

function Choice<T extends string>({ name, value, options, label, onChange }: {
  name: string; value: T; options: readonly T[]; label: (o: T) => string; onChange: (v: T) => void
}) {
  return (
    <div className="grid gap-1">
      {options.map((o) => (
        <label key={o} className="flex items-center gap-2 text-sm">
          <input type="radio" name={name} checked={value === o} onChange={() => onChange(o)} />
          {label(o)}
        </label>
      ))}
    </div>
  )
}

function Bodies({ value, onChange, within }: { value: string[]; onChange: (v: string[]) => void; within?: string[] }) {
  const { t } = useTranslation()
  return (
    <div className="grid gap-1">
      {CONSULTATION_BODIES.filter((b) => !within || within.includes(b)).map((b) => (
        <label key={b} className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={value.includes(b)}
            onChange={() => onChange(value.includes(b) ? value.filter((x) => x !== b) : [...value, b])} />
          {t(`body.${b}`)}
        </label>
      ))}
    </div>
  )
}

/**
 * Legal settings (ADR 0016), for the legal administrator: how the system reads the points of DL 9/2022 that MOP has
 * not yet settled. Every change needs a reason and makes a new version; submitted cases keep their version.
 */
export function RulesPage() {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const current = useQuery({ queryKey: ['rules', 'current'], queryFn: () => api.rules() })
  const history = useQuery({ queryKey: ['rules', 'history'], queryFn: () => api.rulesHistory() })
  const [edited, setDraft] = useState<RuleSet>()
  const [note, setNote] = useState('')
  const draft = edited ?? current.data?.settings // unsaved edits, else the version in force
  const save = useMutation({
    mutationFn: () => api.changeRules(draft!, note),
    onSuccess: () => {
      setNote('')
      setDraft(undefined)
      void qc.invalidateQueries({ queryKey: ['rules'] })
      toast.success(t('rules.saved'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })

  if (current.isError) return <p className="text-sm text-destructive">{t(current.error instanceof ApiError ? current.error.key : 'err.generic')}</p>
  if (!draft || !current.data) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  const set = <K extends keyof RuleSet>(k: K, v: RuleSet[K]) => setDraft({ ...draft, [k]: v })
  const decider = (o: string) => t(`rules.decider.${o}`)
  const months = (k: 'extensionMaxMonths' | 'defaultWorksMonths' | 'maxWorksMonths', label: string) => (
    <div className="flex items-center gap-2">
      <Input id={k} type="number" min={1} max={k === 'extensionMaxMonths' ? 24 : 120} inputMode="numeric" className="max-w-24"
        value={draft[k]} onChange={(e) => set(k, Number(e.target.value))} />
      <Label htmlFor={k} className="font-normal">{label}</Label>
    </div>
  )

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.rules')} description={t('rules.lead')} />
      <Card>
        <CardHeader>
          <CardTitle>{t('rules.version', { n: current.data.version, date: formatDate(current.data.changedAt, i18n.language) })}</CardTitle>
          <CardDescription>{t('rules.frozen')}</CardDescription>
        </CardHeader>
        <CardContent className="grid gap-4">
          <Setting q={1} article="art. 11.º" title={t('rules.q1')}>
            <Choice name="q1" value={draft.simplifiedSkipsPrelim ? 'SKIP' : 'SAME'} options={['SAME', 'SKIP'] as const}
              label={(o) => t(`rules.q1.${o}`)} onChange={(v) => set('simplifiedSkipsPrelim', v === 'SKIP')} />
          </Setting>
          <Setting q={2} article="art. 15.º(3)" title={t('rules.q2')}>
            <Bodies value={draft.consultedBodies} onChange={(v) => setDraft({ ...draft, consultedBodies: v,
              bindingBodies: draft.bindingBodies.filter((b) => v.includes(b)) })} />
          </Setting>
          <Setting q={3} article="art. 15.º" title={t('rules.q3')}>
            <Choice name="q3" value={draft.opinionSilence} options={['FLAG', 'FAVOURABLE', 'WAIT'] as const}
              label={(o) => t(`rules.q3.${o}`)} onChange={(v) => set('opinionSilence', v)} />
          </Setting>
          <Setting q={4} article="arts. 13.º(4), 15.º" title={t('rules.q4')}>
            <Choice name="q4" value={draft.opinionsBeforeDecision} options={['NONE_BLOCK', 'ALL_REQUIRED', 'UNFAVOURABLE_BINDS'] as const}
              label={(o) => t(`rules.q4.${o}`)} onChange={(v) => set('opinionsBeforeDecision', v)} />
            {draft.opinionsBeforeDecision === 'UNFAVOURABLE_BINDS' && (
              <div className="ml-6"><Bodies value={draft.bindingBodies} within={draft.consultedBodies} onChange={(v) => set('bindingBodies', v)} /></div>
            )}
          </Setting>
          <Setting q={5} article="art. 16.º(1)" title={t('rules.q5')}>
            <Choice name="q5" value={draft.extensionGrantedBy} options={['TECHNICIAN', 'DIRECTOR'] as const} label={decider}
              onChange={(v) => set('extensionGrantedBy', v)} />
            {months('extensionMaxMonths', t('rules.q5.max'))}
          </Setting>
          <Setting q={6} article="art. 16.º(1)" title={t('rules.q6')}>
            <Choice name="q6" value={draft.lateDesigns} options={['FLAG', 'LAPSE', 'ARCHIVE'] as const}
              label={(o) => t(`rules.q6.${o}`)} onChange={(v) => set('lateDesigns', v)} />
            {draft.lateDesigns === 'ARCHIVE' && (
              <div className="ml-6 flex items-center gap-2">
                <Input id="archiveNoticeDays" type="number" min={1} max={60} inputMode="numeric" className="max-w-24"
                  value={draft.archiveNoticeDays} onChange={(e) => set('archiveNoticeDays', Number(e.target.value))} />
                <Label htmlFor="archiveNoticeDays" className="font-normal">{t('rules.q6.days')}</Label>
              </div>
            )}
          </Setting>
          <Setting q={7} article="art. 22.º(6)" title={t('rules.q7')}>
            <Choice name="q7" value={draft.licenceClockFrom} options={['TECHNICAL_DESIGNS', 'APPLICATION'] as const}
              label={(o) => t(`rules.q7.${o}`)} onChange={(v) => set('licenceClockFrom', v)} />
          </Setting>
          <Setting q={10} article="art. 27.º" title={t('rules.q10')}>
            <Choice name="q10" value={draft.siteNoticeHolder} options={['INITIALS', 'FULL_NAME'] as const}
              label={(o) => t(`rules.q10.${o}`)} onChange={(v) => set('siteNoticeHolder', v)} />
          </Setting>
          <Setting q={11} article="art. 25.º" title={t('rules.q11')}>
            {months('defaultWorksMonths', t('rules.q11.default'))}
            {months('maxWorksMonths', t('rules.q11.max'))}
          </Setting>
          <Setting q={12} article="art. 30.º" title={t('rules.q12')}>
            <Choice name="q12" value={draft.lapseDeclaredBy} options={['TECHNICIAN', 'DIRECTOR', 'AUTOMATIC'] as const} label={decider}
              onChange={(v) => set('lapseDeclaredBy', v)} />
          </Setting>
          <Setting q={15} article="art. 30.º" title={t('rules.q15')}>
            <Choice name="q15" value={draft.worksExtensionGrantedBy} options={['TECHNICIAN', 'DIRECTOR'] as const} label={decider}
              onChange={(v) => set('worksExtensionGrantedBy', v)} />
          </Setting>
          <Setting q={16} article="Lei 1/2025, art. 5.º-12.º" title={t('rules.q16')}>
            <Choice name="q16" value={draft.enforcementWorkingDays ? 'WORKING' : 'CALENDAR'} options={['WORKING', 'CALENDAR'] as const}
              label={(o) => t(`rules.q16.${o}`)} onChange={(v) => set('enforcementWorkingDays', v === 'WORKING')} />
          </Setting>
          <Setting q={17} article="Lei 1/2025, art. 7.º" title={t('rules.q17')}>
            <Choice name="q17" value={draft.enforcementDecidedBy} options={['HEAD_OF_SERVICE', 'DIRECTOR'] as const}
              label={(o) => t(o === 'DIRECTOR' ? 'rules.decider.DIRECTOR' : 'rules.decider.HEAD_OF_SERVICE')}
              onChange={(v) => set('enforcementDecidedBy', v)} />
          </Setting>
          <Setting q={13} article="arts. 38.º, 39.º" title={t('rules.q13')}>
            <Label htmlFor="committee" className="sr-only">{t('rules.q13')}</Label>
            <Input id="committee" value={draft.inspectionCommittee} onChange={(e) => set('inspectionCommittee', e.target.value)} />
          </Setting>
          <div className="grid gap-2 border-t pt-4">
            <Label htmlFor="rules-note">{t('rules.note')}</Label>
            <Textarea id="rules-note" rows={2} value={note} onChange={(e) => setNote(e.target.value)} placeholder={t('rules.noteHelp')} />
          </div>
        </CardContent>
        <CardFooter className="justify-end">
          <Button disabled={save.isPending} onClick={() => (note.trim() ? save.mutate() : toast.error(t('rev.reason.need')))}>
            {t('rules.save')}
          </Button>
        </CardFooter>
      </Card>
      <Card>
        <CardHeader><CardTitle>{t('rules.history')}</CardTitle></CardHeader>
        <CardContent>
          <ol className="grid gap-3 text-sm">
            {history.data?.map((v) => (
              <li key={v.version}>
                <div className="font-medium">
                  {t('rules.version', { n: v.version, date: formatDate(v.changedAt, i18n.language) })}
                  {v.byMe && <span className="ml-2 text-xs text-muted-foreground">{t('rules.byMe')}</span>}
                </div>
                <p className="text-muted-foreground">{v.note}</p>
              </li>
            ))}
          </ol>
        </CardContent>
      </Card>
    </div>
  )
}
