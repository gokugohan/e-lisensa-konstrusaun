import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { Controller, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useLocation, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { Field } from '@/components/field'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, NativeSelect, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Switch } from '@/components/ui/switch'
import { api, ApiError, type CreateApplication, type EligibilityRequest } from '@/lib/api'
import { USES, WORK_TYPES } from '@/lib/domain'
import { login, useSession } from '@/lib/session'

const num = (min: number, key: string) => z.number({ error: 'val.required' }).min(min, key)

// Mirrors the bean-validation rules of ApplicationDtos.CreateApplication.
const schema = z.object({
  applicantName: z.string().trim().min(1, 'val.required').max(200),
  applicantIdNumber: z.string().trim().min(1, 'val.required').max(40),
  parcelCadastralId: z.string().trim().toUpperCase().regex(/^[A-Z]{3}-[A-Z]{3}-\d{5}$/, 'val.cadastral'),
  workType: z.enum(WORK_TYPES),
  buildingUse: z.enum(USES),
  floors: num(1, 'val.min1').int(),
  grossAreaM2: num(1, 'val.min1'),
  costUsd: num(0, 'val.min0'),
  worksMonths: num(1, 'val.min1').int().max(120, 'err.worksMonthsMax'),
  description: z.string().max(2000).optional(),
  urban: z.boolean(),
  riskZone: z.boolean(),
  externalInfra: z.boolean(),
  envRisk: z.boolean(),
  ownerIsApplicant: z.boolean(),
  landTitled: z.boolean(),
})

export function ApplyPage() {
  const { t } = useTranslation()
  const { loading, me } = useSession()
  const navigate = useNavigate()
  const fromCheck = (useLocation().state ?? undefined) as Partial<EligibilityRequest> | undefined
  const form = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: {
      applicantName: '', applicantIdNumber: '', parcelCadastralId: '', description: '', buildingUse: 'residential',
      workType: WORK_TYPES.find((w) => w === fromCheck?.workType) ?? 'new',
      floors: fromCheck?.floors ?? 1,
      grossAreaM2: fromCheck?.areaM2 ?? 80,
      costUsd: fromCheck?.costUsd ?? 15000,
      worksMonths: 12,
      urban: fromCheck?.urban ?? true,
      riskZone: fromCheck?.riskZone ?? false,
      externalInfra: fromCheck?.externalInfra ?? false,
      envRisk: fromCheck?.envRisk ?? false,
      ownerIsApplicant: true,
      landTitled: true,
    },
  })
  const e = form.formState.errors
  const submit = useMutation({
    // Saves the draft only: the applicant then adds the required documents and submits from the case page
    // (art. 10(2); the server refuses a submission while documents are missing).
    mutationFn: (v: CreateApplication) => api.create(v),
    onSuccess: (a) => {
      toast.success(t('web.created', { ref: a.reference }))
      void navigate(`/applications/${a.id}`)
    },
    onError: (err) => {
      // the server names the invalid fields with translation keys; show them on the form
      if (err instanceof ApiError) {
        Object.entries(err.fields).forEach(([field, key]) => form.setError(field as keyof z.infer<typeof schema>, { message: key }))
      }
      toast.error(t(err instanceof ApiError ? err.key : 'err.generic'))
    },
  })
  const numField = (name: 'floors' | 'grossAreaM2' | 'costUsd' | 'worksMonths', label: string, mode: 'numeric' | 'decimal') => (
    <Field id={name} label={label} error={e[name]?.message}>
      <Input id={name} type="number" inputMode={mode} aria-invalid={!!e[name]} {...form.register(name, { valueAsNumber: true })} />
    </Field>
  )

  if (!loading && !me) {
    return (
      <Card className="mx-auto max-w-md">
        <CardContent className="flex flex-col items-start gap-4 pt-6">
          <p>{t('auth.loginToApply')}</p>
          <Button onClick={login}>{t('auth.login')}</Button>
        </CardContent>
      </Card>
    )
  }

  return (
    <Card className="mx-auto max-w-3xl">
      <CardHeader>
        <CardTitle className="text-xl">{t('apply.title')}</CardTitle>
        <CardDescription>DL 9/2022, art. 10.º</CardDescription>
      </CardHeader>
      <CardContent>
        <form id="apply" className="grid gap-8" noValidate onSubmit={form.handleSubmit((v) => submit.mutate(v))}>
          <fieldset className="grid gap-4 sm:grid-cols-2">
            <legend className="mb-3 text-sm font-semibold">{t('web.applicant')}</legend>
            <Field id="applicantName" label={t('f.name')} error={e.applicantName?.message}>
              <Input id="applicantName" autoComplete="name" aria-invalid={!!e.applicantName} {...form.register('applicantName')} />
            </Field>
            <Field id="applicantIdNumber" label={t('f.id')} error={e.applicantIdNumber?.message}>
              <Input id="applicantIdNumber" aria-invalid={!!e.applicantIdNumber} {...form.register('applicantIdNumber')} />
            </Field>
          </fieldset>

          <fieldset className="grid gap-4 sm:grid-cols-2">
            <legend className="mb-3 text-sm font-semibold">{t('web.works')}</legend>
            <Field id="parcelCadastralId" label={t('f.cadastral')} error={e.parcelCadastralId?.message}>
              <Input id="parcelCadastralId" placeholder="DIL-CRI-00123" aria-invalid={!!e.parcelCadastralId} {...form.register('parcelCadastralId')} />
            </Field>
            <Field id="workType" label={t('f.workType')}>
              <NativeSelect id="workType" {...form.register('workType')}>
                {WORK_TYPES.map((w) => <option key={w} value={w}>{t(`work.${w}`)}</option>)}
              </NativeSelect>
            </Field>
            <Field id="buildingUse" label={t('f.use')}>
              <NativeSelect id="buildingUse" {...form.register('buildingUse')}>
                {USES.map((u) => <option key={u} value={u}>{t(`use.${u}`)}</option>)}
              </NativeSelect>
            </Field>
            {numField('floors', t('f.floors'), 'numeric')}
            {numField('grossAreaM2', t('f.gross'), 'decimal')}
            {numField('costUsd', t('f.cost'), 'decimal')}
            {numField('worksMonths', t('f.worksMonths'), 'numeric')}
            <div className="sm:col-span-2">
              <Field id="description" label={t('f.description')}>
                <Textarea id="description" rows={3} {...form.register('description')} />
              </Field>
            </div>
          </fieldset>

          <fieldset className="grid gap-3 rounded-lg border p-4">
            <legend className="px-1 text-sm font-semibold">{t('web.plotFacts')}</legend>
            {([['urban', 'web.urban'], ['riskZone', 'web.riskZone'], ['externalInfra', 'q.infra'], ['envRisk', 'q.env'], ['ownerIsApplicant', 'f.ownerIsApplicant'], ['landTitled', 'f.landTitled']] as const).map(([name, key]) => (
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
          </fieldset>
        </form>
      </CardContent>
      <CardFooter className="justify-end">
        <Button type="submit" form="apply" disabled={submit.isPending}>{t('apply.createDraft')}</Button>
      </CardFooter>
    </Card>
  )
}
