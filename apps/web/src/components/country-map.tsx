import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Segmented } from '@/components/list-toolbar'
import { api, type PublicStats } from '@/lib/api'
import { cn } from '@/lib/utils'

/**
 * Timor-Leste as a schematic tile map (ADR 0030): one tile per municipality, placed roughly where it lies (Oe-Cusse in
 * the west, Ataúro off Díli, Lautém in the east). No map tiles from outside servers: fast on weak connections and
 * nothing about the visitor leaves for a third party. Colour = one hue from light to dark (magnitude); every tile
 * also shows its number, and a table carries all values for screen readers.
 */
const TILES: { code: string; row: number; col: number }[] = [
  { code: 'ATA', row: 0, col: 3 },
  { code: 'OEC', row: 1, col: 0 }, { code: 'LIQ', row: 1, col: 2 }, { code: 'DIL', row: 1, col: 3 },
  { code: 'MNT', row: 1, col: 4 }, { code: 'BAU', row: 1, col: 5 }, { code: 'LAU', row: 1, col: 6 },
  { code: 'BOB', row: 2, col: 1 }, { code: 'ERM', row: 2, col: 2 }, { code: 'AIL', row: 2, col: 3 },
  { code: 'MNF', row: 2, col: 4 }, { code: 'VIQ', row: 2, col: 5 },
  { code: 'COV', row: 3, col: 1 }, { code: 'AIN', row: 3, col: 2 },
]
type Metric = 'licences' | 'inProgress' | 'openStopOrders'

/** Five steps of the public-works navy, light to dark (dark mode: dark to light). 0 = neutral. */
function step(value: number, max: number) {
  return value <= 0 || max <= 0 ? 0 : Math.max(1, Math.ceil((value / max) * 5))
}
const FILL = [
  'bg-muted text-muted-foreground',
  'bg-[oklch(0.93_0.03_250)] text-[oklch(0.25_0.05_256)] dark:bg-[oklch(0.30_0.04_255)] dark:text-white',
  'bg-[oklch(0.84_0.06_250)] text-[oklch(0.25_0.05_256)] dark:bg-[oklch(0.40_0.07_252)] dark:text-white',
  'bg-[oklch(0.70_0.09_251)] text-[oklch(0.20_0.05_256)] dark:bg-[oklch(0.52_0.09_250)] dark:text-white',
  'bg-[oklch(0.54_0.10_252)] text-white dark:bg-[oklch(0.65_0.10_247)] dark:text-[oklch(0.18_0.04_256)]',
  'bg-[oklch(0.40_0.10_252)] text-white dark:bg-[oklch(0.80_0.09_245)] dark:text-[oklch(0.18_0.04_256)]',
]

export function CountryMap() {
  const { t } = useTranslation()
  const [metric, setMetric] = useState<Metric>('licences')
  const q = useQuery({ queryKey: ['public-stats'], queryFn: () => api.publicStats(), staleTime: 5 * 60_000 })
  const data: PublicStats | undefined = q.data
  const by = new Map((data?.municipalities ?? []).map((m) => [m.code, m]))
  const max = Math.max(0, ...TILES.map((tile) => by.get(tile.code)?.[metric] ?? 0))
  const totals: [Metric, number][] = [['licences', data?.licences ?? 0], ['inProgress', data?.inProgress ?? 0], ['openStopOrders', data?.openStopOrders ?? 0]]

  return (
    <div className="grid gap-8 lg:grid-cols-[1fr_300px]">
      <figure className="grid gap-4 rounded-2xl border bg-card p-5 shadow-xs sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Segmented label={t('map.metric')} value={metric} onChange={setMetric}
            options={totals.map(([m]) => ({ value: m, label: t(`map.m.${m}`) }))} />
          <Legend max={max} />
        </div>
        <div className="overflow-x-auto pb-1">
          <div className="grid min-w-[540px] grid-cols-7 gap-1.5" aria-hidden>
            {TILES.map(({ code, row, col }) => {
              const m = by.get(code)
              const v = m?.[metric] ?? 0
              return (
                <div key={code} style={{ gridRow: row + 1, gridColumn: col + 1 }}
                  className={cn('group relative grid aspect-[4/3] content-between rounded-xl p-2.5 transition-transform hover:z-10 hover:scale-[1.04]', FILL[step(v, max)])}>
                  <span className="truncate text-[11px] font-semibold leading-tight sm:text-xs">{t(`muni.${code}`)}</span>
                  <span className="text-xl font-semibold tabular-nums leading-none sm:text-2xl">{q.isPending ? '·' : v}</span>
                  <span role="tooltip" className="pointer-events-none absolute bottom-full left-1/2 z-20 mb-2 hidden -translate-x-1/2 whitespace-nowrap rounded-md bg-foreground px-3 py-2 text-xs text-background shadow-md group-hover:block">
                    <span className="block font-semibold">{t(`muni.${code}`)}</span>
                    {totals.map(([k]) => <span key={k} className="block">{t(`map.m.${k}`)}: {m?.[k] ?? 0}</span>)}
                  </span>
                </div>
              )
            })}
          </div>
        </div>
        <table className="sr-only">
          <caption>{t('map.title')}</caption>
          <thead><tr><th scope="col">{t('map.municipality')}</th>{totals.map(([k]) => <th key={k} scope="col">{t(`map.m.${k}`)}</th>)}</tr></thead>
          <tbody>
            {TILES.map(({ code }) => (
              <tr key={code}><th scope="row">{t(`muni.${code}`)}</th>{totals.map(([k]) => <td key={k}>{by.get(code)?.[k] ?? 0}</td>)}</tr>
            ))}
          </tbody>
        </table>
        <figcaption className="text-xs leading-relaxed text-muted-foreground">{t('map.note')}</figcaption>
      </figure>
      <div className="grid content-start gap-4">
        {totals.map(([k, n]) => (
          <div key={k} className={cn('grid gap-1 rounded-2xl border bg-card p-5 shadow-xs transition-colors', metric === k && 'border-primary')}>
            <span className="text-sm text-muted-foreground">{t(`map.m.${k}`)}</span>
            <span className="text-3xl font-semibold tabular-nums">{q.isPending ? '—' : n}</span>
            <span className="text-xs text-muted-foreground">{t(`map.h.${k}`)}</span>
          </div>
        ))}
      </div>
    </div>
  )
}

function Legend({ max }: { max: number }) {
  const { t } = useTranslation()
  return (
    <div className="flex items-center gap-2 text-xs text-muted-foreground" aria-hidden>
      <span>{t('map.fewer')}</span>
      <span className="flex gap-0.5">{[1, 2, 3, 4, 5].map((s) => <span key={s} className={cn('h-3 w-6 first:rounded-l last:rounded-r', FILL[s])} />)}</span>
      <span>{t('map.more')}{max > 0 ? ` (${max})` : ''}</span>
    </div>
  )
}
