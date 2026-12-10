import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { CheckCircle2, XCircle, Info } from 'lucide-react'
import { Controller, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { z } from 'zod'
import { Field } from '@/components/field'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, NativeSelect } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Switch } from '@/components/ui/switch'
import { api, type Outcome } from '@/lib/api'
import { EXEMPT_WORK, WORK_TYPES } from '@/lib/domain'

const ALL_WORK = [...WORK_TYPES, ...EXEMPT_WORK] as const

const schema = z.object({
  workType: z.enum(ALL_WORK),
  publicEntity: z.boolean(),
  urban: z.boolean(),
  riskZone: z.boolean(),
  traditionalSingleFamily: z.boolean(),
  floors: z.number({ error: 'val.required' }).int().min(1, 'val.min1'),
  areaM2: z.number({ error: 'val.required' }).min(0, 'val.min0'),
  costUsd: z.number({ error: 'val.required' }).min(0, 'val.min0'),
  externalInfra: z.boolean(),
  envRisk: z.boolean(),
})

const toggles = [
  ['publicEntity', 'q.public'],
  ['urban', 'web.urban'],
  ['riskZone', 'web.riskZone'],
  ['traditionalSingleFamily', 'q.traditional'],
  ['externalInfra', 'q.infra'],
  ['envRisk', 'q.env'],
] as const

const tone: Record<Outcome, 'success' | 'secondary' | 'warning' | 'default' | 'destructive'> = {
  EXEMPT: 'success', PUBLIC_OPINION: 'secondary', SIMPLIFIED: 'warning', FULL: 'default', NOT_ALLOWED: 'destructive',
}

export function EligibilityPage() {
  const { t } = useTranslation()
  const form = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: {
      workType: 'new', publicEntity: false, urban: true, riskZone: false, traditionalSingleFamily: false,
      floors: 1, areaM2: 80, costUsd: 15000, externalInfra: false, envRisk: false,
    },
  })
  const check = useMutation({ mutationFn: api.eligibility })
  const e = form.formState.errors
  const r = check.data
  const canApply = r && (r.outcome === 'SIMPLIFIED' || r.outcome === 'FULL')

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_380px]">
      <Card>
        <CardHeader>
          <CardTitle className="text-xl">{t('check.title')}</CardTitle>
          <CardDescription>{t('check.lead')}</CardDescription>
        </CardHeader>
        <CardContent>
          <form id="eligibility" className="grid gap-5" onSubmit={form.handleSubmit((v) => check.mutate(v))} noValidate>
            <Field id="workType" label={t('q.work')}>
              <NativeSelect id="workType" {...form.register('workType')}>
                {ALL_WORK.map((w) => <option key={w} value={w}>{t(`work.${w}`)}</option>)}
              </NativeSelect>
            </Field>
            <div className="grid gap-4 sm:grid-cols-3">
              <Field id="floors" label={t('q.floors')} error={e.floors?.message}>
                <Input id="floors" type="number" inputMode="numeric" aria-invalid={!!e.floors} {...form.register('floors', { valueAsNumber: true })} />
              </Field>
              <Field id="areaM2" label={t('q.area')} error={e.areaM2?.message}>
                <Input id="areaM2" type="number" inputMode="decimal" aria-invalid={!!e.areaM2} {...form.register('areaM2', { valueAsNumber: true })} />
              </Field>
              <Field id="costUsd" label={t('q.cost')} error={e.costUsd?.message}>
                <Input id="costUsd" type="number" inputMode="decimal" aria-invalid={!!e.costUsd} {...form.register('costUsd', { valueAsNumber: true })} />
              </Field>
            </div>
            <div className="grid gap-3 rounded-lg border p-4">
              {toggles.map(([name, key]) => (
                <Controller
                  key={name}
                  control={form.control}
                  name={name}
                  render={({ field }) => (
                    <div className="flex items-center justify-between gap-4">
                      <Label htmlFor={name} className="font-normal leading-snug">{t(key)}</Label>
                      <Switch id={name} checked={field.value} onCheckedChange={field.onChange} />
                    </div>
                  )}
                />
              ))}
            </div>
          </form>
        </CardContent>
        <CardFooter>
          <Button type="submit" form="eligibility" disabled={check.isPending}>{t('web.check')}</Button>
        </CardFooter>
      </Card>

      <Card aria-live="polite">
        <CardHeader>
          <CardTitle>{t('result.title')}</CardTitle>
          {check.isError && <CardDescription className="text-destructive">{t('err.network')}</CardDescription>}
        </CardHeader>
        {r && (
          <CardContent className="grid gap-4">
            <Badge variant={tone[r.outcome]} className="text-sm">{t(`outcome.${r.outcome}`)}</Badge>
            <p className="text-sm">{t(r.reasonKey)}</p>
            <ul className="grid gap-2 text-sm">
              {r.checks.map((c) => (
                <li key={c.key} className="flex items-center gap-2">
                  {c.ok ? <CheckCircle2 className="size-4 text-success" aria-hidden /> : <XCircle className="size-4 text-muted-foreground" aria-hidden />}
                  <span className={c.ok ? '' : 'text-muted-foreground'}>{t(c.key)}</span>
                </li>
              ))}
            </ul>
            <p className="flex gap-2 rounded-md bg-muted px-3 py-2 text-xs leading-relaxed text-muted-foreground">
              <Info className="mt-0.5 size-3.5 shrink-0" aria-hidden />
              <span>{t('disc.checkNote')} <Link to="/disclaimer" className="font-medium text-primary underline-offset-4 hover:underline">{t('disc.readMore')}</Link></span>
            </p>
            {canApply && (
              <Button asChild>
                <Link to="/apply" state={form.getValues()}>{t('result.apply')}</Link>
              </Button>
            )}
          </CardContent>
        )}
      </Card>
    </div>
  )
}
