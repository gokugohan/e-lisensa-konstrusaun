import {
  ArrowRight, BadgeCheck, CalendarClock, Check, ClipboardCheck, FilePlus2, Languages, LifeBuoy, QrCode, ShieldCheck,
} from 'lucide-react'
import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { CountryMap } from '@/components/country-map'
import { PublicFooter, PublicHeader } from '@/components/public-layout'
import { useBrandingFavicon } from '@/lib/branding'
import { login, useSession } from '@/lib/session'
import { cn } from '@/lib/utils'

/**
 * The public landing page at "/" (owner's request, ADR 0029): what the service is, the four things a citizen comes to
 * do, the procedure in six steps with its legal deadlines (DL 9/2022), and where to get help in person (art. 52).
 * No coat of arms or ministry logo (rule 7); the sample licence card is marked SPECIMEN. The staff layout (sidebar)
 * starts after login.
 */
export function LandingPage() {
  const { t } = useTranslation()
  const { me } = useSession()
  useBrandingFavicon()
  useEffect(() => { document.title = `e-Lisensa · ${t('landing.title')}` }, [t])
  const services = [
    { icon: ClipboardCheck, key: 'check', to: '/check' },
    { icon: FilePlus2, key: 'apply', to: me ? '/start' : undefined },
    { icon: BadgeCheck, key: 'verify', to: '/verify' },
    { icon: LifeBuoy, key: 'help', to: '/help' },
  ] as const
  return (
    <div className="min-h-svh bg-background text-foreground">
      <PublicHeader />
      <main>
        {/* Hero */}
        <section className="relative overflow-hidden border-b bg-sidebar text-sidebar-foreground">
          {/* Dili and Ataúro (photo: Diamantino Soares, CC BY-SA 4.0, Wikimedia Commons; cropped, resized, recoloured by the overlay) */}
          <img src="/hero-dili.webp" srcSet="/hero-dili-960.webp 960w, /hero-dili.webp 1600w" sizes="100vw" alt="" aria-hidden
            fetchPriority="high" decoding="async" className="pointer-events-none absolute inset-0 size-full object-cover object-[center_45%]" />
          {/* navy overlay: strongest behind the text so it stays readable (WCAG contrast) */}
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-r from-sidebar from-25% via-sidebar/80 via-55% to-sidebar/20 max-lg:to-sidebar/70" aria-hidden />
          <div className="pointer-events-none absolute inset-x-0 bottom-0 h-24 bg-gradient-to-t from-sidebar/80 to-transparent" aria-hidden />
          <div className="relative mx-auto grid max-w-7xl items-center gap-12 px-4 py-16 md:px-6 lg:grid-cols-[1.15fr_1fr] lg:py-24">
            <div className="grid gap-6">
              <p className="inline-flex w-fit items-center gap-2 rounded-full border border-sidebar-border bg-sidebar-accent px-3 py-1 text-xs font-medium uppercase tracking-wider text-sidebar-muted">
                <span className="size-1.5 rounded-full bg-brand" aria-hidden />{t('landing.eyebrow')}
              </p>
              <h1 className="text-4xl font-semibold leading-tight tracking-tight sm:text-5xl">{t('home.title')}</h1>
              <p className="max-w-2xl text-lg leading-relaxed text-sidebar-muted">{t('home.lead')}</p>
              <div className="flex flex-wrap gap-3">
                <Link to="/check" className="inline-flex h-12 items-center gap-2 rounded-lg bg-brand px-5 font-semibold text-[oklch(0.25_0.05_60)] transition-opacity hover:opacity-90">
                  <ClipboardCheck className="size-5" aria-hidden />{t('home.checkFirst')}
                </Link>
                {me ? (
                  <Link to="/start" className="inline-flex h-12 items-center gap-2 rounded-lg border border-sidebar-border bg-sidebar-accent px-5 font-semibold transition-colors hover:bg-sidebar-accent/70">
                    {t('landing.workspace')}<ArrowRight className="size-5" aria-hidden />
                  </Link>
                ) : (
                  <button type="button" onClick={login} className="inline-flex h-12 items-center gap-2 rounded-lg border border-sidebar-border bg-sidebar-accent px-5 font-semibold transition-colors hover:bg-sidebar-accent/70">
                    {t('home.start')}<ArrowRight className="size-5" aria-hidden />
                  </button>
                )}
              </div>
              <ul className="flex flex-wrap gap-x-6 gap-y-2 text-sm text-sidebar-muted">
                {['landing.point.days', 'landing.point.qr', 'landing.point.lang'].map((k) => (
                  <li key={k} className="inline-flex items-center gap-2"><Check className="size-4 text-brand" aria-hidden />{t(k)}</li>
                ))}
              </ul>
            </div>
            <SampleLicence />
          </div>
          <p className="relative mx-auto max-w-7xl px-4 pb-3 text-right text-[11px] text-sidebar-muted md:px-6">
            {t('landing.photo')}{' '}
            <a href="https://commons.wikimedia.org/wiki/File:Dili_municipality.jpg" target="_blank" rel="noopener noreferrer" className="underline underline-offset-2 hover:text-sidebar-foreground">Diamantino Soares</a>,{' '}
            <a href="https://creativecommons.org/licenses/by-sa/4.0/" target="_blank" rel="noopener noreferrer license" className="underline underline-offset-2 hover:text-sidebar-foreground">CC BY-SA 4.0</a>
          </p>
        </section>

        {/* Services */}
        <section id="services" className="mx-auto max-w-7xl scroll-mt-20 px-4 py-16 md:px-6">
          <SectionTitle eyebrow={t('landing.services.eyebrow')} title={t('landing.services.title')} />
          <ul className="mt-10 grid gap-5 sm:grid-cols-2 xl:grid-cols-4">
            {services.map(({ icon: Icon, key, to }) => {
              const body = (
                <>
                  <span className="grid size-12 place-items-center rounded-xl bg-primary/10 text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground">
                    <Icon className="size-6" aria-hidden />
                  </span>
                  <span className="grid gap-1.5">
                    <span className="text-lg font-semibold">{t(`landing.svc.${key}.title`)}</span>
                    <span className="text-sm leading-relaxed text-muted-foreground">{t(`landing.svc.${key}.body`)}</span>
                  </span>
                  <span className="mt-auto inline-flex items-center gap-1 text-sm font-medium text-primary">
                    {t(`landing.svc.${key}.cta`)}<ArrowRight className="size-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
                  </span>
                </>
              )
              const cls = 'group flex h-full flex-col gap-5 rounded-2xl border bg-card p-6 text-left shadow-xs transition-shadow hover:shadow-md focus-visible:outline-2 focus-visible:outline-primary'
              return (
                <li key={key}>
                  {to ? <Link to={to} className={cls}>{body}</Link> : <button type="button" onClick={login} className={cn(cls, 'w-full')}>{body}</button>}
                </li>
              )
            })}
          </ul>
        </section>

        {/* Licences across the country (ADR 0030) */}
        <section id="map" className="scroll-mt-20 border-t bg-muted/40">
          <div className="mx-auto max-w-7xl px-4 py-16 md:px-6">
            <SectionTitle eyebrow={t('map.eyebrow')} title={t('map.title')} lead={t('map.lead')} />
            <div className="mt-10"><CountryMap /></div>
          </div>
        </section>

        {/* Procedure */}
        <section id="process" className="scroll-mt-20 border-y bg-muted/40">
          <div className="mx-auto max-w-7xl px-4 py-16 md:px-6">
            <SectionTitle eyebrow={t('landing.process.eyebrow')} title={t('home.steps.title')} lead={t('home.deadlines')} />
            <ol className="mt-10 grid gap-5 md:grid-cols-2 xl:grid-cols-3">
              {[1, 2, 3, 4, 5, 6].map((n) => (
                <li key={n} className="flex gap-4 rounded-2xl border bg-card p-6 shadow-xs">
                  <span className="grid size-10 shrink-0 place-items-center rounded-full bg-primary text-sm font-semibold text-primary-foreground" aria-hidden>{n}</span>
                  <span className="grid gap-1.5">
                    <span className="font-semibold">{t(`case.stage.${n}`)}</span>
                    <span className="text-sm leading-relaxed text-muted-foreground">{t(`home.step.${n}`)}</span>
                  </span>
                </li>
              ))}
            </ol>
          </div>
        </section>

        {/* Who needs a licence */}
        <section className="mx-auto max-w-7xl px-4 py-16 md:px-6">
          <SectionTitle eyebrow={t('landing.rules.eyebrow')} title={t('landing.rules.title')} />
          <div className="mt-10 grid gap-5 lg:grid-cols-3">
            <RuleCard title={t('home.who.title')} tone="primary" items={[t('home.who.1'), t('home.who.2'), t('home.who.3')]} />
            <RuleCard title={t('home.simple.title')} tone="brand" items={[t('home.simple.body')]} />
            <RuleCard title={t('home.exempt.title')} tone="muted" items={[t('home.exempt.1'), t('home.exempt.2')]} />
          </div>
          <p className="mt-6 text-sm text-muted-foreground">
            {t('landing.rules.sure')} <Link to="/check" className="font-medium text-primary underline-offset-4 hover:underline">{t('home.checkFirst')}</Link>
          </p>
        </section>

        {/* Trust + in-person help */}
        <section className="border-t bg-muted/40">
          <div className="mx-auto grid max-w-7xl gap-5 px-4 py-16 md:px-6 lg:grid-cols-4">
            {([
              [CalendarClock, 'landing.trust.deadlines'],
              [ShieldCheck, 'landing.trust.privacy'],
              [QrCode, 'landing.trust.qr'],
              [Languages, 'landing.trust.lang'],
            ] as const).map(([Icon, k]) => (
              <div key={k} className="grid content-start gap-3">
                <Icon className="size-6 text-primary" aria-hidden />
                <span className="font-semibold">{t(`${k}.title`)}</span>
                <span className="text-sm leading-relaxed text-muted-foreground">{t(`${k}.body`)}</span>
              </div>
            ))}
          </div>
          <div className="mx-auto max-w-7xl px-4 pb-16 md:px-6">
            <div className="flex flex-wrap items-center justify-between gap-6 rounded-2xl bg-sidebar p-8 text-sidebar-foreground">
              <div className="grid max-w-3xl gap-2">
                <span className="text-xl font-semibold">{t('home.help.title')}</span>
                <span className="text-sm leading-relaxed text-sidebar-muted">{t('home.help.body')}</span>
              </div>
              <Link to="/help" className="inline-flex h-11 items-center gap-2 rounded-lg bg-brand px-5 font-semibold text-[oklch(0.25_0.05_60)] hover:opacity-90">
                <LifeBuoy className="size-5" aria-hidden />{t('landing.helpCta')}
              </Link>
            </div>
          </div>
        </section>
      </main>
      <PublicFooter />
    </div>
  )
}

function SectionTitle({ eyebrow, title, lead }: { eyebrow: string; title: string; lead?: string }) {
  return (
    <div className="grid max-w-3xl gap-3">
      <p className="text-xs font-semibold uppercase tracking-wider text-primary">{eyebrow}</p>
      <h2 className="text-3xl font-semibold tracking-tight">{title}</h2>
      {lead && <p className="leading-relaxed text-muted-foreground">{lead}</p>}
    </div>
  )
}

function RuleCard({ title, items, tone }: { title: string; items: string[]; tone: 'primary' | 'brand' | 'muted' }) {
  return (
    <div className={cn('grid content-start gap-4 rounded-2xl border bg-card p-6 shadow-xs border-t-4',
      tone === 'primary' ? 'border-t-primary' : tone === 'brand' ? 'border-t-brand' : 'border-t-muted-foreground/40')}>
      <h3 className="text-lg font-semibold">{title}</h3>
      <ul className="grid gap-2.5">
        {items.map((i) => <li key={i} className="flex gap-2.5 text-sm leading-relaxed text-muted-foreground"><Check className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />{i}</li>)}
      </ul>
    </div>
  )
}

/** A sample licence card, decorative and marked SPECIMEN (rule 7): what the applicant receives, at a glance. */
function SampleLicence() {
  const { t } = useTranslation()
  return (
    <div className="relative mx-auto w-full max-w-md" aria-hidden>
      <div className="absolute -inset-4 rotate-2 rounded-3xl bg-brand/20" />
      <div className="relative grid gap-5 rounded-2xl bg-card p-6 text-card-foreground shadow-2xl">
        <div className="flex items-start justify-between gap-4">
          <div className="grid gap-1">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">{t('landing.sample.kind')}</span>
            <span className="font-mono text-lg font-semibold">LC-2026-0001</span>
          </div>
          <span className="rounded-full bg-success/15 px-2.5 py-1 text-xs font-semibold text-success">{t('landing.sample.valid')}</span>
        </div>
        <dl className="grid grid-cols-2 gap-3 text-sm">
          <div><dt className="text-xs text-muted-foreground">{t('f.cadastral')}</dt><dd className="font-mono">DIL-DAL-00001</dd></div>
          <div><dt className="text-xs text-muted-foreground">{t('f.workType')}</dt><dd>{t('work.new')}</dd></div>
          <div><dt className="text-xs text-muted-foreground">{t('landing.sample.holder')}</dt><dd>A. M. X.</dd></div>
          <div><dt className="text-xs text-muted-foreground">{t('f.worksMonths')}</dt><dd>12</dd></div>
        </dl>
        <div className="grid gap-2">
          <div className="flex gap-1.5">
            {[0, 1, 2, 3, 4, 5].map((i) => <span key={i} className={cn('h-1.5 flex-1 rounded-full', i < 4 ? 'bg-primary' : 'bg-muted')} />)}
          </div>
          <span className="text-xs text-muted-foreground">{t('case.stage.5')}</span>
        </div>
        <div className="flex items-center justify-between gap-4 border-t pt-4">
          <span className="grid size-16 place-items-center rounded-lg border-2 border-dashed text-muted-foreground"><QrCode className="size-9" /></span>
          <span className="rotate-[-8deg] rounded border-2 border-destructive/70 px-2 py-0.5 text-sm font-bold uppercase tracking-widest text-destructive/80">Specimen</span>
        </div>
      </div>
    </div>
  )
}
