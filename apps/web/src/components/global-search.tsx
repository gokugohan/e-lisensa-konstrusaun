import { useQuery } from '@tanstack/react-query'
import { CornerDownLeft, FileText, Gavel, Search } from 'lucide-react'
import { useEffect, useId, useMemo, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { api } from '@/lib/api'
import { useSession } from '@/lib/session'
import { cn } from '@/lib/utils'

export type SearchPage = { to: string; label: string }
type Hit = { key: string; to: string; label: string; detail?: string; kind: 'page' | 'case' | 'enforcement' }

/**
 * Header search (Ctrl / ⌘ + K): the pages the person may open, and the cases already listed for them (work queue,
 * own applications, enforcement). It reads what the server already lets them see; it is not a new way to reach data.
 */
export function GlobalSearch({ pages }: { pages: SearchPage[] }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { isApplicant, isTechnician, isDirector, isHeadOfService } = useSession()
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(0)
  const input = useRef<HTMLInputElement>(null)
  const box = useRef<HTMLDivElement>(null)
  const listId = useId()

  const queue = useQuery({ queryKey: ['queue'], queryFn: api.queue, enabled: isTechnician && open })
  const mine = useQuery({ queryKey: ['mine'], queryFn: () => api.mine(), enabled: isApplicant && open })
  const enf = useQuery({ queryKey: ['enforcement-list'], queryFn: () => api.enforcementCases(), enabled: (isTechnician || isDirector || isHeadOfService) && open })

  const hits = useMemo<Hit[]>(() => {
    const n = text.trim().toLowerCase()
    const match = (...v: (string | undefined)[]) => !n || v.some((x) => x?.toLowerCase().includes(n))
    const out: Hit[] = pages.filter((p) => match(p.label)).map((p) => ({ key: 'p' + p.to, to: p.to, label: p.label, kind: 'page' }))
    if (n) {
      for (const c of queue.data ?? []) if (match(c.reference, c.applicantName, c.parcelCadastralId))
        out.push({ key: 'q' + c.id, to: `/officer/applications/${c.id}`, label: c.reference, detail: `${c.parcelCadastralId} · ${t(`status.${c.status}`)}`, kind: 'case' })
      for (const c of mine.data ?? []) if (match(c.reference, c.parcelCadastralId))
        out.push({ key: 'm' + c.id, to: `/applications/${c.id}`, label: c.reference, detail: `${c.parcelCadastralId} · ${t(`status.${c.status}`)}`, kind: 'case' })
      for (const c of enf.data ?? []) if (match(c.reference, c.parcelCadastralId, c.location))
        out.push({ key: 'e' + c.id, to: `/enforcement/${c.id}`, label: c.reference, detail: `${c.parcelCadastralId} · ${t(`enf.status.${c.status}`)}`, kind: 'enforcement' })
    }
    return out.slice(0, 12)
  }, [text, pages, queue.data, mine.data, enf.data, t])

  useEffect(() => {
    const key = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') { e.preventDefault(); input.current?.focus(); setOpen(true) }
    }
    const away = (e: MouseEvent) => { if (box.current && !box.current.contains(e.target as Node)) setOpen(false) }
    window.addEventListener('keydown', key)
    document.addEventListener('mousedown', away)
    return () => { window.removeEventListener('keydown', key); document.removeEventListener('mousedown', away) }
  }, [])
  useEffect(() => setActive(0), [text])

  const go = (h: Hit | undefined) => {
    if (!h) return
    navigate(h.to)
    setOpen(false)
    setText('')
    input.current?.blur()
  }
  const isMac = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform)

  return (
    <div ref={box} className="relative w-full max-w-md">
      <Search className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden />
      <input ref={input} type="text" value={text} placeholder={t('search.placeholder')}
        role="combobox" aria-expanded={open} aria-controls={listId} aria-autocomplete="list" aria-label={t('search.label')}
        aria-activedescendant={open && hits[active] ? `${listId}-${active}` : undefined}
        onFocus={() => setOpen(true)} onChange={(e) => { setText(e.target.value); setOpen(true) }}
        onKeyDown={(e) => {
          if (e.key === 'ArrowDown') { e.preventDefault(); setActive((a) => Math.min(a + 1, hits.length - 1)) }
          else if (e.key === 'ArrowUp') { e.preventDefault(); setActive((a) => Math.max(a - 1, 0)) }
          else if (e.key === 'Enter') { e.preventDefault(); go(hits[active]) }
          else if (e.key === 'Escape') { setOpen(false); input.current?.blur() }
        }}
        className="h-11 w-full rounded-lg border bg-background pl-10 pr-16 text-sm outline-none transition-colors placeholder:text-muted-foreground focus:border-primary focus:ring-3 focus:ring-primary/15" />
      <kbd className="pointer-events-none absolute right-2.5 top-1/2 -translate-y-1/2 rounded-md border bg-muted px-1.5 py-0.5 text-[11px] font-medium text-muted-foreground">
        {isMac ? '⌘' : 'Ctrl'} K
      </kbd>
      {open && (
        <ul id={listId} role="listbox" aria-label={t('search.label')}
          className="absolute inset-x-0 top-full z-50 mt-2 max-h-96 overflow-y-auto rounded-xl border bg-popover p-1.5 text-popover-foreground shadow-lg">
          {hits.length === 0 && <li className="px-3 py-6 text-center text-sm text-muted-foreground">{t('search.none')}</li>}
          {hits.map((h, i) => {
            const Icon = h.kind === 'enforcement' ? Gavel : h.kind === 'case' ? FileText : CornerDownLeft
            return (
              <li key={h.key} id={`${listId}-${i}`} role="option" aria-selected={i === active}
                onMouseEnter={() => setActive(i)} onMouseDown={(e) => { e.preventDefault(); go(h) }}
                className={cn('flex cursor-pointer items-center gap-3 rounded-lg px-3 py-2 text-sm', i === active && 'bg-accent text-accent-foreground')}>
                <Icon className="size-4 shrink-0 text-muted-foreground" aria-hidden />
                <span className="min-w-0 flex-1 truncate font-medium">{h.label}</span>
                {h.detail && <span className="truncate text-xs text-muted-foreground">{h.detail}</span>}
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}
