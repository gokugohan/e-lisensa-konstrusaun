import { Cookie, X } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

/**
 * First-visit notice (ADR 0033): one small bar, not a modal, combining the cookie notice (essential cookies only: a
 * notice, not a consent request, since there is nothing optional to refuse) and the disclaimer's summary. Remembered
 * once dismissed; a new VERSION shows it again when the text changes.
 */
const KEY = 'elisensa.notice'
const VERSION = '1'

function seen() {
  try { return localStorage.getItem(KEY) === VERSION } catch { return false }
}

export function NoticeBar() {
  const { t } = useTranslation()
  const [open, setOpen] = useState(() => !seen())
  if (!open) return null
  const close = () => {
    try { localStorage.setItem(KEY, VERSION) } catch { /* private window: shown again next visit */ }
    setOpen(false)
  }
  return (
    <section role="region" aria-label={t('notice.label')}
      className="fixed inset-x-3 bottom-3 z-40 mx-auto max-w-4xl rounded-2xl border bg-card p-4 text-card-foreground shadow-2xl sm:inset-x-6 sm:p-5">
      <div className="flex flex-wrap items-start gap-4">
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-primary/10 text-primary"><Cookie className="size-5" aria-hidden /></span>
        <div className="grid min-w-0 flex-1 basis-72 gap-1 text-sm leading-relaxed">
          <p><span className="font-semibold">{t('notice.cookiesTitle')}</span> {t('notice.cookies')}</p>
          <p className="text-muted-foreground">{t('notice.disclaimer')}</p>
        </div>
        <div className="flex w-full flex-wrap items-center gap-2 sm:w-auto sm:self-center">
          <Link to="/privacy" className="rounded-lg px-3 py-2 text-sm font-medium text-primary underline-offset-4 hover:underline">{t('privacy.title')}</Link>
          <Link to="/disclaimer" className="rounded-lg px-3 py-2 text-sm font-medium text-primary underline-offset-4 hover:underline">{t('disc.title')}</Link>
          <button type="button" onClick={close} className="h-10 rounded-lg bg-primary px-5 text-sm font-semibold text-primary-foreground hover:opacity-90">{t('notice.ok')}</button>
        </div>
        <button type="button" onClick={close} aria-label={t('nav.close')} className="absolute right-2 top-2 grid size-8 place-items-center rounded-md text-muted-foreground hover:text-foreground sm:hidden">
          <X className="size-4" aria-hidden />
        </button>
      </div>
    </section>
  )
}
