import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { api, ApiError, type ApplicationView } from '@/lib/api'

/**
 * Applicant, draft: submit once the stage-1 documents of the checklist are in (DL 9/2022 art. 10(2)).
 * The server re-checks the checklist and starts MOP's 30-working-day clock (art. 13(2)).
 */
export function DraftSubmitPanel({ a }: { a: ApplicationView }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const checklist = useQuery({ queryKey: ['checklist', a.id], queryFn: () => api.checklist(a.id) })
  const missing = (checklist.data ?? []).filter((i) => i.stage === 1 && !i.uploaded)
  const submit = useMutation({
    mutationFn: () => api.submitDraft(a.id),
    onSuccess: (next) => {
      qc.setQueryData(['application', a.id], next)
      toast.success(t('web.decided'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })

  return (
    <Card className="border-warning">
      <CardHeader>
        <CardTitle>{t('draft.title')}</CardTitle>
        <CardDescription>{t('draft.help')}</CardDescription>
      </CardHeader>
      {missing.length > 0 && (
        <CardContent>
          <p className="text-sm">{t('draft.missing', { n: missing.length })}</p>
        </CardContent>
      )}
      <CardFooter>
        <Button disabled={submit.isPending || checklist.isPending || missing.length > 0} onClick={() => submit.mutate()}>
          {t('draft.submit')}
        </Button>
      </CardFooter>
    </Card>
  )
}
