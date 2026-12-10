import { AlertTriangle, BookOpen, FlaskConical, Languages, Map, Scale, ShieldCheck } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { PageHeader } from '@/components/page-header'
import { Card, CardContent } from '@/components/ui/card'
import { useBranding } from '@/lib/branding'

/**
 * The public disclaimer (ADR 0032): what on this site is informative and what is binding. The legal wording is a
 * draft for MOP's lawyers to approve; it must exist in Tetum, Portuguese and English (rule 3).
 */
const SECTIONS = [
  { key: 'test', icon: FlaskConical },
  { key: 'check', icon: AlertTriangle },
  { key: 'law', icon: Scale },
  { key: 'decisions', icon: BookOpen },
  { key: 'translation', icon: Languages },
  { key: 'map', icon: Map },
  { key: 'data', icon: ShieldCheck },
] as const

export function DisclaimerPage() {
  const { t } = useTranslation()
  const { supportEmail, supportPhone } = useBranding()
  return (
    <div className="mx-auto grid max-w-4xl gap-6">
      <PageHeader title={t('disc.title')} description={t('disc.lead')} />
      <Card>
        <CardContent className="grid gap-0 divide-y">
          {SECTIONS.map(({ key, icon: Icon }) => (
            <section key={key} className="flex gap-4 py-5 first:pt-0 last:pb-0">
              <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-primary/10 text-primary"><Icon className="size-5" aria-hidden /></span>
              <div className="grid gap-1.5">
                <h2 className="font-semibold">{t(`disc.${key}.title`)}</h2>
                <p className="text-sm leading-relaxed text-muted-foreground">{t(`disc.${key}.body`)}</p>
              </div>
            </section>
          ))}
        </CardContent>
      </Card>
      <p className="text-sm text-muted-foreground">
        {t('disc.contact')}{' '}
        {supportEmail || supportPhone
          ? [supportEmail, supportPhone].filter(Boolean).join(' · ')
          : <Link to="/help" className="font-medium text-primary underline-offset-4 hover:underline">{t('nav.help')}</Link>}
      </p>
      <p className="text-xs text-muted-foreground">{t('disc.draft')}</p>
    </div>
  )
}
