import { Navigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { useSession } from '@/lib/session'

/**
 * Where each role starts after login (the server sends every login to /start). Staff go to their work, an applicant to
 * their applications; the public eligibility page stays one click away in the menu. The first matching role wins.
 * This is convenience only: what a role may do is always checked by the server.
 */
export function startPath(roles: string[]): string {
  const has = (r: string) => roles.includes(r)
  // MOP staff start at their overview (dashboard); the work lists are one click away
  if (has('mop-technician') || has('head-of-service') || has('director-general')) return '/dashboard'
  if (roles.some((r) => r.startsWith('body-'))) return '/body'
  if (has('system-admin')) return '/system/status'
  if (has('legal-admin')) return '/admin/rules'
  if (has('applicant')) return '/applications'
  return '/'
}

export function StartPage() {
  const { t } = useTranslation()
  const { loading, me } = useSession()
  if (loading) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  return <Navigate to={me ? startPath(me.roles) : '/'} replace />
}
