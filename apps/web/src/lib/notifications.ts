import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, type NotificationView } from '@/lib/api'
import { formatDate } from '@/lib/format'

/** Polls every 60 s (ADR 0005); only for a signed-in user. */
export function useNotifications(enabled: boolean) {
  return useQuery({ queryKey: ['notifications'], queryFn: () => api.notifications(), enabled, refetchInterval: 60_000,
    staleTime: 0 }) // opening the page always re-reads (a notice may have arrived since the last poll)
}

/** The words of a notice: translation key + parameters (no personal data, rule 6). */
export function useNoticeText() {
  const { t, i18n } = useTranslation()
  return (n: NotificationView) => t(n.messageKey, {
    ref: n.params.ref ?? '',
    kind: n.params.kind ? t(`kind.${n.params.kind}`) : '',
    due: n.params.due ? formatDate(n.params.due, i18n.language) : '',
    date: n.params.date ? formatDate(n.params.date, i18n.language) : '',
    emb: n.params.emb ?? '',
    measure: n.params.measure ? t(`enf.measure.${n.params.measure}`) : '',
  })
}
