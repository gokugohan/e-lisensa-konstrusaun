import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Bell } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { Card, CardContent } from '@/components/ui/card'
import { api, ApiError, type NotificationView } from '@/lib/api'
import { useNoticeText, useNotifications } from '@/lib/notifications'
import { formatDate } from '@/lib/format'
import { useSession } from '@/lib/session'
import { cn } from '@/lib/utils'
import { PageHeader } from '@/components/page-header'

/** Where a notice leads, for this user's role. */
export function useCaseLink() {
  const { isApplicant, isTechnician, isDirector, isBody } = useSession()
  return (n: NotificationView) => n.params.caseId ? `/enforcement/${n.params.caseId}` : !n.applicationId ? undefined
    : isApplicant ? `/applications/${n.applicationId}`
    : isTechnician ? `/officer/applications/${n.applicationId}`
    : isDirector ? `/director/applications/${n.applicationId}`
    : isBody ? '/body' : undefined
}

/** Header bell with the number of unread notices. */
export function NotificationBell() {
  const { t } = useTranslation()
  const { me } = useSession()
  const q = useNotifications(!!me)
  if (!me) return null
  const unread = (q.data ?? []).filter((n) => !n.read).length
  return (
    <Link to="/notifications" className="relative grid size-11 shrink-0 place-items-center rounded-full border bg-background text-muted-foreground transition-colors hover:bg-muted hover:text-foreground" aria-label={t('notif.title') + (unread ? ` (${unread})` : '')}>
      <Bell className="size-5" aria-hidden />
      {unread > 0 && (
        <span className="absolute -right-0.5 -top-0.5 grid min-w-4 place-items-center rounded-full bg-destructive px-1 text-[10px] font-medium text-white">
          {unread}
        </span>
      )}
    </Link>
  )
}

/** The user's notices (own + their role's shared inbox), newest first; opening one marks it read. */
export function NotificationsPage() {
  const { t, i18n } = useTranslation()
  const { me } = useSession()
  const q = useNotifications(!!me)
  const text = useNoticeText()
  const link = useCaseLink()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const read = useMutation({
    mutationFn: (id: string) => api.markNotificationRead(id),
    onSuccess: () => void qc.invalidateQueries({ queryKey: ['notifications'] }),
  })

  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  return (
    <div className="grid gap-6">
      <PageHeader title={t('notif.title')} description={t('notif.lead')} />
      {q.data?.length === 0 && <p className="text-sm text-muted-foreground">{t('notif.none')}</p>}
      <div className="grid gap-2">
        {q.data?.map((n) => {
          const to = link(n)
          return (
            <Card key={n.id} className={cn('py-3', !n.read && 'border-primary')}>
              <CardContent className="flex flex-wrap items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className={cn('text-sm', !n.read && 'font-medium')}>{text(n)}</div>
                  <div className="text-xs text-muted-foreground">{formatDate(n.createdAt, i18n.language)}</div>
                </div>
                <div className="flex gap-2">
                  {to && (
                    <button type="button" className="text-sm underline-offset-4 hover:underline"
                      onClick={() => { if (!n.read) read.mutate(n.id); void navigate(to) }}>
                      {t('notif.open')}
                    </button>
                  )}
                  {!n.read && (
                    <button type="button" className="text-sm text-muted-foreground underline-offset-4 hover:underline"
                      onClick={() => read.mutate(n.id)}>
                      {t('notif.markRead')}
                    </button>
                  )}
                </div>
              </CardContent>
            </Card>
          )
        })}
      </div>
    </div>
  )
}
