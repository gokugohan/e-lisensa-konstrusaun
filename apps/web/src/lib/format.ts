const locale = (lang: string) => (lang === 'en' ? 'en-GB' : 'pt-PT') // no CLDR data for Tetum; Portuguese formats are used locally

/** Dates as day-month-year, the form used in Timor-Leste. Accepts ISO date or date-time. */
export function formatDate(iso: string | undefined, lang: string) {
  if (!iso) return '—'
  const d = new Date(iso.length === 10 ? `${iso}T00:00:00` : iso)
  return new Intl.DateTimeFormat(locale(lang), { day: '2-digit', month: 'short', year: 'numeric' }).format(d)
}

export function formatUsd(n: number) {
  return `US$ ${new Intl.NumberFormat('en-US', { maximumFractionDigits: 0 }).format(n)}`
}
