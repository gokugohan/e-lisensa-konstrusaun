import { useQueryClient } from '@tanstack/react-query'
import {
  Activity, BadgeCheck, Settings, CalendarDays, LayoutDashboard, ScrollText, Users, ClipboardCheck, FilePlus2, FileSignature, FolderOpen, Gavel, Inbox, LifeBuoy, LogIn,
  MapPin, Menu, MessagesSquare, Moon, PanelLeftClose, PanelLeftOpen, Scale, Sun, X, type LucideIcon,
} from 'lucide-react'
import { toast } from 'sonner'
import { useTranslation } from 'react-i18next'
import { useEffect, useMemo, useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { AccountMenu } from '@/components/account-menu'
import { Brand } from '@/components/brand'
import { useBrandingFavicon } from '@/lib/branding'
import { ErrorBoundary } from '@/components/error-boundary'
import { GlobalSearch } from '@/components/global-search'
import { NotificationBell } from '@/pages/notifications-page'
import { LANGS } from '@/lib/i18n'
import { pendingVisits, useOutbox } from '@/lib/outbox'
import { login, logout, useSession } from '@/lib/session'
import { useTheme } from '@/lib/theme'
import { cn } from '@/lib/utils'

/**
 * The application frame (admin-dashboard pattern): a collapsible navy sidebar with the navigation grouped by purpose,
 * and a header with the sidebar toggle, a global search (Ctrl / ⌘ K), theme, language, notifications and the
 * account menu. On phones the sidebar opens as a drawer. Showing or hiding an item is convenience: the server checks
 * every action.
 */
type Need = 'applicant' | 'technician' | 'director' | 'body' | 'legalAdmin' | 'enforcement' | 'systemAdmin'
type Item = { to: string; key: string; icon: LucideIcon; end?: boolean; need?: Need }
const GROUPS: { key: string; items: Item[] }[] = [
  {
    key: 'nav.group.work',
    items: [
      { to: '/dashboard', key: 'nav.dashboard', icon: LayoutDashboard, need: 'enforcement' },
      { to: '/applications', key: 'nav.mine', icon: FolderOpen, need: 'applicant' },
      { to: '/apply', key: 'web.newApp', icon: FilePlus2, need: 'applicant' },
      { to: '/officer', key: 'nav.queue', icon: Inbox, need: 'technician' },
      { to: '/director', key: 'nav.director', icon: FileSignature, need: 'director' },
      { to: '/body', key: 'nav.body', icon: MessagesSquare, need: 'body' },
      { to: '/inspector', key: 'nav.visits', icon: MapPin, need: 'technician' },
      { to: '/enforcement', key: 'nav.enforcement', icon: Gavel, need: 'enforcement' },
    ],
  },
  {
    key: 'nav.group.admin',
    items: [
      { to: '/system/status', key: 'nav.sys.status', icon: Activity, need: 'systemAdmin' },
      { to: '/system/users', key: 'nav.sys.users', icon: Users, need: 'systemAdmin' },
      { to: '/system/holidays', key: 'nav.sys.holidays', icon: CalendarDays, need: 'systemAdmin' },
      { to: '/system/audit', key: 'nav.sys.audit', icon: ScrollText, need: 'systemAdmin' },
      { to: '/system/settings', key: 'nav.sys.settings', icon: Settings, need: 'systemAdmin' },
      { to: '/admin/rules', key: 'nav.rules', icon: Scale, need: 'legalAdmin' },
    ],
  },
  {
    key: 'nav.group.public',
    items: [
      { to: '/check', key: 'nav.check', icon: ClipboardCheck },
      { to: '/verify', key: 'nav.verify', icon: BadgeCheck },
    ],
  },
  { key: 'nav.group.support', items: [{ to: '/help', key: 'nav.help', icon: LifeBuoy }] },
]

/** Sends the inspector's waiting visits when the phone is back online, on whatever page it is (ADR 0022). */
function OutboxSync() {
  const { t } = useTranslation()
  const qc = useQueryClient()
  useOutbox((n) => {
    toast.success(t('visit.sentN', { n }))
    void qc.invalidateQueries({ queryKey: ['visits'] })
    void qc.invalidateQueries({ queryKey: ['agenda'] })
    void qc.invalidateQueries({ queryKey: ['enforcement'] })
    void qc.invalidateQueries({ queryKey: ['enforcement-list'] })
  }, true)
  return null
}

/** The navigation items this person may see. */
function useVisibleGroups() {
  const { isApplicant, isTechnician, isDirector, isBody, isLegalAdmin, isHeadOfService, isSystemAdmin } = useSession()
  const allowed: Record<Need, boolean> = {
    applicant: isApplicant, technician: isTechnician, director: isDirector, body: isBody, legalAdmin: isLegalAdmin,
    enforcement: isTechnician || isDirector || isHeadOfService, systemAdmin: isSystemAdmin,
  }
  return GROUPS.map((g) => ({ ...g, items: g.items.filter((i) => !i.need || allowed[i.need]) })).filter((g) => g.items.length > 0)
}

/** The role shown with the person's name: the same order as their start page (ADR 0024). */
function useRoleLabel() {
  const { t } = useTranslation()
  const s = useSession()
  const role = s.isTechnician ? 'technician' : s.isHeadOfService ? 'head' : s.isDirector ? 'director' : s.isBody ? 'body'
    : s.isLegalAdmin ? 'legal-admin' : s.isSystemAdmin ? 'system-admin' : s.isApplicant ? 'applicant' : null
  return role ? t(`role.short.${role}`) : ''
}

const COLLAPSE_KEY = 'elisensa.sidebar'
function useCollapsed() {
  const [collapsed, set] = useState(() => { try { return localStorage.getItem(COLLAPSE_KEY) === 'collapsed' } catch { return false } })
  const toggle = () => set((c) => {
    try { localStorage.setItem(COLLAPSE_KEY, c ? 'open' : 'collapsed') } catch { /* this visit only */ }
    return !c
  })
  return { collapsed, toggle }
}

function Sidebar({ collapsed = false, onNavigate }: { collapsed?: boolean; onNavigate?: () => void }) {
  const { t } = useTranslation()
  const groups = useVisibleGroups()
  return (
    <div className="flex h-full flex-col border-r border-sidebar-border bg-sidebar text-sidebar-foreground">
      <div className={cn('flex h-[72px] shrink-0 items-center border-t-[3px] border-t-brand', collapsed ? 'justify-center' : 'px-6')}>
        <NavLink to="/" className="flex items-center gap-3" aria-label="e-Lisensa">
          <Brand compact={collapsed} tone="navy" size={42} />
        </NavLink>
      </div>
      <nav aria-label={t('nav.main')} className={cn('flex-1 overflow-y-auto pb-6 pt-4', collapsed ? 'px-3' : 'px-4')}>
        {groups.map((g) => (
          <div key={g.key} className="mb-6">
            {collapsed
              ? <div className="mx-auto mb-3 h-px w-6 bg-sidebar-border" aria-hidden />
              : <div className="mb-3 px-3 text-xs font-medium uppercase tracking-wider text-sidebar-muted">{t(g.key)}</div>}
            <ul className="grid gap-1">
              {g.items.map(({ to, key, icon: Icon, end }) => (
                <li key={to}>
                  <NavLink to={to} end={end} onClick={onNavigate} title={collapsed ? t(key) : undefined}
                    className={({ isActive }) => cn(
                      'group relative flex min-h-11 items-center gap-3 rounded-lg text-sm font-medium transition-colors',
                      collapsed ? 'justify-center px-2' : 'px-3',
                      'text-sidebar-foreground/80 hover:bg-sidebar-accent hover:text-sidebar-foreground focus-visible:outline-2 focus-visible:outline-brand',
                      isActive && 'bg-sidebar-accent text-sidebar-foreground',
                    )}>
                    {({ isActive }) => (
                      <>
                        <Icon className={cn('size-5 shrink-0', isActive ? 'text-brand' : 'text-sidebar-muted group-hover:text-sidebar-foreground')} aria-hidden />
                        <span className={collapsed ? 'sr-only' : 'truncate'}>{t(key)}</span>
                      </>
                    )}
                  </NavLink>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </nav>
      {!collapsed && (
        <div className="m-4 rounded-2xl bg-sidebar-accent p-4 text-xs leading-relaxed text-sidebar-muted">
          <div className="mb-1 font-semibold text-sidebar-foreground">{t('app.lawTitle')}</div>
          {t('app.lawLine')}
        </div>
      )}
    </div>
  )
}

function Header({ onToggle, collapsed }: { onToggle: () => void; collapsed: boolean }) {
  const { t, i18n } = useTranslation()
  const { me } = useSession()
  const { theme, toggle } = useTheme()
  const roleLabel = useRoleLabel()
  const groups = useVisibleGroups()
  const pages = useMemo(() => groups.flatMap((g) => g.items.map((i) => ({ to: i.to, label: t(i.key) }))), [groups, t])
  // Visits kept on the phone would be lost (and could be sent under the next person's name): ask first.
  const leave = async () => {
    const waiting = await pendingVisits().then((v) => v.length).catch(() => 0)
    if (waiting > 0 && !window.confirm(t('visit.logoutWarn'))) return
    await logout()
  }
  const round = 'grid size-11 shrink-0 place-items-center rounded-full border bg-background text-muted-foreground transition-colors hover:bg-muted hover:text-foreground'
  return (
    <header className="sticky top-0 z-30 flex h-[72px] items-center gap-3 border-b bg-background px-4 lg:px-6">
      <button type="button" onClick={onToggle} aria-label={t(collapsed ? 'nav.expand' : 'nav.collapse')} title={t(collapsed ? 'nav.expand' : 'nav.collapse')}
        className="hidden size-11 shrink-0 place-items-center rounded-lg border text-muted-foreground transition-colors hover:bg-muted hover:text-foreground lg:grid">
        {collapsed ? <PanelLeftOpen className="size-5" aria-hidden /> : <PanelLeftClose className="size-5" aria-hidden />}
      </button>
      <div className="hidden min-w-0 flex-1 md:block"><GlobalSearch pages={pages} /></div>
      <span className="ml-auto hidden rounded-full border border-warning bg-warning/15 px-2.5 py-1 text-xs font-medium text-warning-strong xl:inline" title={t('web.devBanner')}>
        {t('web.testEnv')}
      </span>
      <div className="ml-auto flex items-center gap-2 md:ml-0 md:gap-3">
        <button type="button" onClick={toggle} aria-label={t(theme === 'dark' ? 'theme.toLight' : 'theme.toDark')} title={t(theme === 'dark' ? 'theme.toLight' : 'theme.toDark')} className={round}>
          {theme === 'dark' ? <Sun className="size-5" aria-hidden /> : <Moon className="size-5" aria-hidden />}
        </button>
        <div className="flex rounded-full border p-1 text-xs" role="group" aria-label="Language">
          {LANGS.map((l) => (
            <button key={l.code} type="button" lang={l.code} aria-pressed={i18n.language === l.code}
              onClick={() => void i18n.changeLanguage(l.code)}
              className={cn('rounded-full px-2.5 py-1.5 font-medium transition-colors', i18n.language === l.code ? 'bg-primary text-primary-foreground' : 'text-muted-foreground hover:text-foreground')}>
              {l.code.toUpperCase()}
            </button>
          ))}
        </div>
        {me ? (
          <>
            <NotificationBell />
            <AccountMenu name={me.displayName} role={roleLabel} onLogout={() => void leave()} />
          </>
        ) : (
          <button type="button" onClick={login}
            className="inline-flex h-11 items-center gap-2 rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground transition-opacity hover:opacity-90">
            <LogIn className="size-4" aria-hidden />{t('auth.login')}
          </button>
        )}
      </div>
    </header>
  )
}

export function AppShell() {
  const { t } = useTranslation()
  const { isTechnician } = useSession()
  const { pathname } = useLocation()
  const [drawer, setDrawer] = useState(false)
  const { collapsed, toggle } = useCollapsed()
  useBrandingFavicon()
  // A new page opens at the top (BrowserRouter keeps the old scroll position otherwise), and the drawer closes.
  // Block body on purpose: newer browsers return a Promise from scrollTo, which React would treat as a clean-up.
  useEffect(() => { window.scrollTo(0, 0); setDrawer(false) }, [pathname])
  useEffect(() => {
    if (!drawer) return
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') setDrawer(false) }
    window.addEventListener('keydown', esc)
    return () => window.removeEventListener('keydown', esc)
  }, [drawer])
  return (
    <div className="min-h-svh bg-muted/40">
      {isTechnician && <OutboxSync />}
      <aside className={cn('fixed inset-y-0 left-0 z-40 hidden transition-[width] duration-200 lg:block', collapsed ? 'w-[90px]' : 'w-[290px]')}>
        <Sidebar collapsed={collapsed} />
      </aside>
      {drawer && (
        <div className="fixed inset-0 z-50 lg:hidden" role="dialog" aria-modal="true" aria-label={t('nav.main')}>
          <button type="button" className="absolute inset-0 bg-black/50" aria-label={t('nav.close')} onClick={() => setDrawer(false)} />
          <div className="absolute inset-y-0 left-0 w-[290px] max-w-[85vw] shadow-xl">
            <Sidebar onNavigate={() => setDrawer(false)} />
            <button type="button" onClick={() => setDrawer(false)} aria-label={t('nav.close')}
              className="absolute right-3 top-6 grid size-8 place-items-center rounded-md text-sidebar-muted hover:text-sidebar-foreground">
              <X className="size-4" aria-hidden />
            </button>
          </div>
        </div>
      )}
      <div className={cn('transition-[padding] duration-200', collapsed ? 'lg:pl-[90px]' : 'lg:pl-[290px]')}>
        <div className="flex items-center lg:hidden">
          <button type="button" onClick={() => setDrawer(true)} aria-label={t('nav.menu')}
            className="fixed left-3 top-[14px] z-40 grid size-11 place-items-center rounded-lg border bg-background text-muted-foreground">
            <Menu className="size-5" aria-hidden />
          </button>
        </div>
        <div className="max-lg:[&>header]:pl-16"><Header onToggle={toggle} collapsed={collapsed} /></div>
        <main className="mx-auto max-w-screen-2xl p-4 md:p-6">
          <ErrorBoundary key={pathname}>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>
    </div>
  )
}
