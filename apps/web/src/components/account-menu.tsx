import { ChevronDown, LifeBuoy, LogOut } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

/** The signed-in person in the header: initials, name and role, with Help and Log out in a small menu. */
export function AccountMenu({ name, role, onLogout }: { name: string; role: string; onLogout: () => void }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!open) return
    const away = (e: MouseEvent) => { if (box.current && !box.current.contains(e.target as Node)) setOpen(false) }
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') setOpen(false) }
    document.addEventListener('mousedown', away)
    window.addEventListener('keydown', esc)
    return () => { document.removeEventListener('mousedown', away); window.removeEventListener('keydown', esc) }
  }, [open])
  const initials = name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0]!.toUpperCase()).join('')
  return (
    <div ref={box} className="relative">
      <button type="button" aria-label={t('nav.account')} aria-haspopup="menu" aria-expanded={open} onClick={() => setOpen((o) => !o)}
        className="flex items-center gap-3 rounded-full py-1 pl-1 pr-2 transition-colors hover:bg-muted">
        <span className="grid size-10 place-items-center rounded-full bg-primary text-sm font-semibold text-primary-foreground" aria-hidden>{initials}</span>
        <span className="hidden text-left leading-tight md:grid">
          <span className="text-sm font-medium">{name}</span>
          <span className="text-xs text-muted-foreground">{role}</span>
        </span>
        <ChevronDown className={`hidden size-4 text-muted-foreground transition-transform md:block ${open ? 'rotate-180' : ''}`} aria-hidden />
      </button>
      {open && (
        <div role="menu" className="absolute right-0 top-full z-50 mt-3 w-64 rounded-2xl border bg-popover p-3 text-popover-foreground shadow-lg">
          <div className="border-b px-3 pb-3">
            <div className="font-medium">{name}</div>
            <div className="text-xs text-muted-foreground">{role}</div>
          </div>
          <div className="grid gap-1 pt-2">
            <Link role="menuitem" to="/help" onClick={() => setOpen(false)}
              className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm hover:bg-muted">
              <LifeBuoy className="size-4 text-muted-foreground" aria-hidden />{t('nav.help')}
            </Link>
            <button role="menuitem" type="button" onClick={() => { setOpen(false); onLogout() }}
              className="flex items-center gap-3 rounded-lg px-3 py-2 text-left text-sm hover:bg-muted">
              <LogOut className="size-4 text-muted-foreground" aria-hidden />{t('auth.logout')}
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
