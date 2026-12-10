import { ChevronRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

/**
 * The header every page shares: the title (badges sit right after it) and a one-line description on the left;
 * the breadcrumb (Home › section › page) and the page's main actions on the right.
 */
export function PageHeader({ eyebrow, title, description, actions, children }: {
  /** The section the page belongs to (shown in the breadcrumb). */
  eyebrow?: ReactNode
  title: ReactNode
  description?: ReactNode
  actions?: ReactNode
  /** Badges or a date shown next to the title. */
  children?: ReactNode
}) {
  const { t } = useTranslation()
  return (
    <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3">
      <div className="grid min-w-0 gap-1">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-xl font-semibold tracking-tight sm:text-2xl">{title}</h1>
          {children}
        </div>
        {description && <p className="max-w-3xl text-sm text-muted-foreground">{description}</p>}
      </div>
      <div className="flex flex-col items-start gap-3 sm:items-end">
        <nav aria-label={t('crumb.label')}>
          <ol className="flex flex-wrap items-center gap-1.5 text-sm">
            <li><Link to="/start" className="text-muted-foreground transition-colors hover:text-foreground">{t('crumb.home')}</Link></li>
            {eyebrow && (
              <li className="flex items-center gap-1.5 text-muted-foreground">
                <ChevronRight className="size-3.5" aria-hidden />{eyebrow}
              </li>
            )}
            <li className="flex items-center gap-1.5 font-medium text-foreground" aria-current="page">
              <ChevronRight className="size-3.5 text-muted-foreground" aria-hidden />{title}
            </li>
          </ol>
        </nav>
        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </div>
  )
}
