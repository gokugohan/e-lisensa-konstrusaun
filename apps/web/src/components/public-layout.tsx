import { ArrowRight, LogIn, Moon, Sun } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, Outlet, useLocation } from 'react-router'
import { useEffect } from 'react'
import { Brand } from '@/components/brand'
import { NoticeBar } from '@/components/notice-bar'
import { ErrorBoundary } from '@/components/error-boundary'
import { useBranding, useBrandingFavicon } from '@/lib/branding'
import { LANGS } from '@/lib/i18n'
import { login, useSession } from '@/lib/session'
import { useTheme } from '@/lib/theme'
import { cn } from '@/lib/utils'

/**
 * The public frame (ADR 0029, 0031): the landing page's header and footer, for pages anyone may open without logging
 * in (check, verify, help, disclaimer, stop-order status), logged in or not (owner's choice: one look for public pages).
 */
export function PublicLayout() {
  const { pathname } = useLocation()
  useBrandingFavicon()
  useEffect(() => { window.scrollTo(0, 0) }, [pathname])
  return (
    <div className="flex min-h-svh flex-col bg-muted/40 text-foreground">
      <PublicHeader />
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-8 md:px-6 md:py-10">
        <ErrorBoundary key={pathname}><Outlet /></ErrorBoundary>
      </main>
      <PublicFooter />
    </div>
  )
}

/** On public pages the section links go to the landing page's sections. */
export function PublicHeader() {
  const { t, i18n } = useTranslation()
  const { me } = useSession()
  const { theme, toggle } = useTheme()
  return (
    <header className="sticky top-0 z-30 border-b border-t-[3px] border-t-brand bg-background/90 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-7xl items-center gap-3 px-4 sm:gap-6 md:px-6">
        <Link to="/" className="min-w-0 shrink" aria-label={t('crumb.home')}><Brand size={40} /></Link>
        <nav aria-label={t('nav.main')} className="hidden items-center gap-1 text-sm font-medium lg:flex">
          <a href="/#services" className="rounded-md px-3 py-2 text-muted-foreground hover:text-foreground">{t('landing.nav.services')}</a>
          <a href="/#map" className="rounded-md px-3 py-2 text-muted-foreground hover:text-foreground">{t('landing.nav.map')}</a>
          <a href="/#process" className="rounded-md px-3 py-2 text-muted-foreground hover:text-foreground">{t('landing.nav.process')}</a>
          <Link to="/verify" className="rounded-md px-3 py-2 text-muted-foreground hover:text-foreground">{t('nav.verify')}</Link>
          <Link to="/help" className="rounded-md px-3 py-2 text-muted-foreground hover:text-foreground">{t('nav.help')}</Link>
        </nav>
        <div className="ml-auto flex items-center gap-2">
          <button type="button" onClick={toggle} aria-label={t(theme === 'dark' ? 'theme.toLight' : 'theme.toDark')}
            className="hidden size-10 place-items-center rounded-full border text-muted-foreground hover:text-foreground sm:grid">
            {theme === 'dark' ? <Sun className="size-4" aria-hidden /> : <Moon className="size-4" aria-hidden />}
          </button>
          <div className="flex rounded-full border p-0.5 text-xs sm:p-1" role="group" aria-label="Language">
            {LANGS.map((l) => (
              <button key={l.code} type="button" lang={l.code} aria-pressed={i18n.language === l.code} onClick={() => void i18n.changeLanguage(l.code)}
                className={cn('rounded-full px-2 py-1.5 font-medium sm:px-2.5', i18n.language === l.code ? 'bg-primary text-primary-foreground' : 'text-muted-foreground hover:text-foreground')}>
                {l.code.toUpperCase()}
              </button>
            ))}
          </div>
          {me ? (
            <Link to="/start" className="inline-flex h-10 items-center gap-2 rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90">
              {t('landing.workspace')}<ArrowRight className="size-4" aria-hidden />
            </Link>
          ) : (
            <button type="button" onClick={login} className="inline-flex h-10 items-center gap-2 rounded-lg bg-primary px-3 text-sm font-medium text-primary-foreground hover:opacity-90 sm:px-4">
              <LogIn className="hidden size-4 sm:block" aria-hidden />{t('auth.login')}
            </button>
          )}
        </div>
      </div>
    </header>
  )
}

export function PublicFooter() {
  const { t } = useTranslation()
  const { supportEmail, supportPhone } = useBranding()
  return (
    <footer className="bg-sidebar text-sidebar-muted">
      <NoticeBar />
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-12 text-sm md:grid-cols-3 md:px-6">
        <div className="grid content-start gap-3">
          <span className="text-sidebar-foreground"><Brand tone="navy" size={44} /></span>
          <span>{t('landing.footer.about')}</span>
          {(supportEmail || supportPhone) && (
            <span className="grid gap-1">
              <span className="font-semibold text-sidebar-foreground">{t('landing.footer.contact')}</span>
              {supportEmail && <a href={`mailto:${supportEmail}`} className="hover:text-sidebar-foreground">{supportEmail}</a>}
              {supportPhone && <a href={`tel:${supportPhone.replace(/[^+0-9]/g, '')}`} className="hover:text-sidebar-foreground">{supportPhone}</a>}
            </span>
          )}
        </div>
        <div className="grid content-start gap-2">
          <span className="font-semibold text-sidebar-foreground">{t('landing.footer.services')}</span>
          <Link to="/check" className="hover:text-sidebar-foreground">{t('nav.check')}</Link>
          <Link to="/verify" className="hover:text-sidebar-foreground">{t('nav.verify')}</Link>
          <Link to="/help" className="hover:text-sidebar-foreground">{t('nav.help')}</Link>
        </div>
        <div className="grid content-start gap-2">
          <span className="font-semibold text-sidebar-foreground">{t('app.lawTitle')}</span>
          <span>{t('app.lawLine')}</span>
          <span className="text-xs leading-relaxed">{t('disc.short')} <Link to="/disclaimer" className="text-sidebar-foreground underline underline-offset-4">{t('disc.readMore')}</Link></span>
        </div>
      </div>
      <div className="border-t border-sidebar-border">
        <div className="mx-auto flex max-w-7xl flex-wrap justify-between gap-2 px-4 py-4 text-xs md:px-6">
          <span>{t('landing.footer.copy', { year: new Date().getFullYear() })} · <Link to="/disclaimer" className="underline-offset-4 hover:text-sidebar-foreground hover:underline">{t('disc.title')}</Link> · <Link to="/privacy" className="underline-offset-4 hover:text-sidebar-foreground hover:underline">{t('privacy.title')}</Link></span>
          <span className="text-brand">{t('web.devBanner')}</span>
        </div>
      </div>
    </footer>
  )
}
