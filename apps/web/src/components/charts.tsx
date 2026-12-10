import type { LucideIcon } from 'lucide-react'
import { cn } from '@/lib/utils'

/**
 * Two small chart forms for the dashboards, built in plain HTML (no chart library):
 * - BarList: magnitude per category, one series (one hue, no legend; value at the bar tip).
 * - SegmentBar: one whole split into status parts, with a legend (icon + label + count): colour is never alone.
 * Marks follow the house specs: bars <= 24 px thick with a 4 px rounded data end and a square baseline, 2 px surface
 * gaps between segments, text in text colours (never the mark colour), a hover / focus tooltip per mark, and a
 * screen-reader table with every value.
 */

export function BarList({ rows, caption, unit }: { rows: { key: string; label: string; value: number }[]; caption: string; unit: (n: number) => string }) {
  const max = Math.max(1, ...rows.map((r) => r.value))
  const total = rows.reduce((s, r) => s + r.value, 0)
  return (
    <figure className="grid gap-3">
      <ul className="grid gap-3" aria-hidden>
        {rows.map((r) => (
          <li key={r.key} className="group relative grid grid-cols-[minmax(7rem,11rem)_1fr] items-center gap-3">
            <span className="truncate text-sm text-muted-foreground">{r.label}</span>
            <span className="flex items-center gap-2">
              <span className="h-4 rounded-r-[4px] bg-primary transition-opacity group-hover:opacity-80"
                style={{ width: r.value === 0 ? 0 : `max(4px, calc(${(r.value / max) * 100}% - 3rem))` }} />
              <span className="text-sm font-medium tabular-nums">{r.value}</span>
            </span>
            <Tip>{r.label}: {unit(r.value)} · {total ? Math.round((r.value / total) * 100) : 0}%</Tip>
          </li>
        ))}
      </ul>
      <table className="sr-only">
        <caption>{caption}</caption>
        <tbody>{rows.map((r) => <tr key={r.key}><th scope="row">{r.label}</th><td>{unit(r.value)}</td></tr>)}</tbody>
      </table>
    </figure>
  )
}

export type Part = { key: string; label: string; value: number; color: string; icon: LucideIcon }

export function SegmentBar({ parts, caption, unit }: { parts: Part[]; caption: string; unit: (n: number) => string }) {
  const total = parts.reduce((s, p) => s + p.value, 0)
  const shown = parts.filter((p) => p.value > 0)
  return (
    <figure className="grid gap-4">
      <div className="flex h-3 gap-[2px]" aria-hidden>
        {total === 0 && <span className="h-full w-full rounded-[4px] bg-muted" />}
        {shown.map((p, i) => (
          <span key={p.key} className="group relative h-full" style={{ flexGrow: p.value, flexBasis: 0 }}>
            <span className={cn('block h-full', i === 0 && 'rounded-l-[4px]', i === shown.length - 1 && 'rounded-r-[4px]')} style={{ background: p.color }} />
            <Tip>{p.label}: {unit(p.value)} · {Math.round((p.value / total) * 100)}%</Tip>
          </span>
        ))}
      </div>
      <ul className="grid gap-2.5">
        {parts.map(({ key, label, value, color, icon: Icon }) => (
          <li key={key} className="flex items-center gap-2.5 text-sm">
            <span className="size-2.5 shrink-0 rounded-full" style={{ background: color }} aria-hidden />
            <Icon className="size-4 shrink-0 text-muted-foreground" aria-hidden />
            <span className="min-w-0 flex-1 truncate text-muted-foreground">{label}</span>
            <span className="font-medium tabular-nums">{value}</span>
          </li>
        ))}
      </ul>
      <table className="sr-only">
        <caption>{caption}</caption>
        <tbody>{parts.map((p) => <tr key={p.key}><th scope="row">{p.label}</th><td>{unit(p.value)}</td></tr>)}</tbody>
      </table>
    </figure>
  )
}

/** Shown on hover or keyboard focus of the mark's row (the hit target is the whole row, not only the thin mark). */
function Tip({ children }: { children: React.ReactNode }) {
  return (
    <span role="tooltip" className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-2 -translate-x-1/2 whitespace-nowrap rounded-md bg-foreground px-2.5 py-1.5 text-xs font-medium text-background opacity-0 shadow-md transition-opacity group-hover:opacity-100 group-focus:opacity-100">
      {children}
    </span>
  )
}
