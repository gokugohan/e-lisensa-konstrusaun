import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { api, type ApplicationView } from '@/lib/api'
import { formatDate } from '@/lib/format'

/** Before consultations there is nothing to show. */
const BEFORE = new Set(['DRAFT', 'SUBMITTED', 'WAITING_APPLICANT'])

/**
 * The applicant sees the external opinions on their own case (DL 9/2022 art. 15; transparency): body, result,
 * reasons, dates. Never who answered.
 */
export function OpinionsForApplicant({ a }: { a: ApplicationView }) {
  const { t, i18n } = useTranslation()
  const q = useQuery({ queryKey: ['opinions', a.id], queryFn: () => api.opinions(a.id), enabled: !BEFORE.has(a.status) })
  if (!q.data || q.data.length === 0) return null
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('case.consultations')}</CardTitle>
        <CardDescription>DL 9/2022, art. 15.º</CardDescription>
      </CardHeader>
      <CardContent>
        <ul className="grid gap-2 text-sm">
          {q.data.map((c) => (
            <li key={c.id} className="rounded-md border p-2">
              <div className="font-medium">{t(`body.${c.body}`)}</div>
              <div className="text-muted-foreground">
                {c.result
                  ? `${t(`opinion.${c.result}`)}${c.tacit ? ` (${t('consult.tacit')})` : ''} · ${formatDate(c.answeredOn, i18n.language)}`
                  : t('consult.pending')}
              </div>
              {c.note && <p className="mt-1">{c.note}</p>}
            </li>
          ))}
        </ul>
      </CardContent>
    </Card>
  )
}
