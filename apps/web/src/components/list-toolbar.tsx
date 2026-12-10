import { Inbox, Search } from 'lucide-react'
import type { ReactNode } from 'react'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { TableHead } from '@/components/ui/table'
import { cn } from '@/lib/utils'

/** The list pattern every work list shares: filter tabs and search above, the table, a count below. */

export function Segmented<T extends string>({ value, options, onChange, label }: {
  value: T
  options: { value: T; label: string; count?: number }[]
  onChange: (v: T) => void
  label: string
}) {
  return (
    <div className="inline-flex flex-wrap rounded-lg bg-muted p-1" role="group" aria-label={label}>
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={value === o.value} onClick={() => onChange(o.value)}
          className={cn('inline-flex items-center gap-2 rounded-md px-3 py-1.5 text-sm font-medium transition-colors',
            value === o.value ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground')}>
          {o.label}
          {o.count !== undefined && (
            <span className={cn('rounded-full px-1.5 text-xs tabular-nums', value === o.value ? 'bg-primary/10 text-primary' : 'bg-background/60')}>{o.count}</span>
          )}
        </button>
      ))}
    </div>
  )
}

export function SearchBox({ value, onChange, placeholder }: { value: string; onChange: (v: string) => void; placeholder: string }) {
  return (
    <div className="relative ml-auto w-full sm:w-72">
      <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden />
      <Input type="search" value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder} aria-label={placeholder} className="pl-9" />
    </div>
  )
}

export function ListCard({ toolbar, footer, children }: { toolbar?: ReactNode; footer?: ReactNode; children: ReactNode }) {
  return (
    <Card className="gap-0 overflow-hidden py-0">
      {toolbar && <div className="flex flex-wrap items-center gap-3 border-b p-3">{toolbar}</div>}
      {children}
      {footer && <div className="border-t px-4 py-2.5 text-xs text-muted-foreground">{footer}</div>}
    </Card>
  )
}

export function EmptyList({ text }: { text: string }) {
  return (
    <div className="grid place-items-center gap-2 px-6 py-14 text-center">
      <Inbox className="size-8 text-muted-foreground/60" aria-hidden />
      <p className="text-sm text-muted-foreground">{text}</p>
    </div>
  )
}

export function Th({ children }: { children: ReactNode }) {
  return <TableHead className="h-11 px-4 text-xs font-semibold uppercase tracking-wide text-muted-foreground">{children}</TableHead>
}

/** Case-insensitive match of a search text against some fields. */
export const matches = (needle: string, ...fields: (string | undefined)[]) => {
  const n = needle.trim().toLowerCase()
  return !n || fields.some((f) => f?.toLowerCase().includes(n))
}
