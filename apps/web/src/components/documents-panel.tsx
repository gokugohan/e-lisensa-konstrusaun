import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { NativeSelect } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError, type ApplicationView, type Status } from '@/lib/api'
import { formatDate } from '@/lib/format'

/** Which stage's documents the applicant may upload now. The server enforces the same rule. */
const OPEN_STAGE: Partial<Record<Status, 1 | 2 | 3 | 4>> = { DRAFT: 1, WAITING_APPLICANT: 1, PRELIM_APPROVED: 2, LICENCE_APPROVED: 3, WORKS: 4 }

/**
 * Documents of the application (DL 9/2022 arts. 10(2), 17): list and download for the applicant and MOP staff;
 * upload for the applicant while a stage is open. Every file is size-, type- and virus-checked by the server.
 */
export function DocumentsPanel({ a, canUpload }: { a: ApplicationView; canUpload: boolean }) {
  const { t, i18n } = useTranslation()
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['documents', a.id], queryFn: () => api.documents(a.id) })
  const stage = canUpload ? OPEN_STAGE[a.status] : undefined
  const checklist = useQuery({ queryKey: ['checklist', a.id], queryFn: () => api.checklist(a.id), enabled: !!stage })
  const required = (checklist.data ?? []).filter((i) => i.stage === stage)
  const kindsQ = useQuery({ queryKey: ['document-kinds'], queryFn: () => api.documentKinds(), staleTime: Infinity, enabled: !!stage })
  const kinds = stage ? (kindsQ.data ?? []).filter((k) => k.stage === stage) : []
  const [kind, setKind] = useState('')
  const remove = useMutation({
    mutationFn: (documentId: string) => api.removeDocument(a.id, documentId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['documents', a.id] })
      void qc.invalidateQueries({ queryKey: ['checklist', a.id] })
      void qc.invalidateQueries({ queryKey: ['application', a.id] })
      toast.success(t('docs.removed'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })
  const fileRef = useRef<HTMLInputElement>(null)
  const upload = useMutation({
    mutationFn: (f: File) => api.uploadDocument(a.id, kind || kinds[0].kind, f),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['documents', a.id] })
      void qc.invalidateQueries({ queryKey: ['checklist', a.id] })
      void qc.invalidateQueries({ queryKey: ['application', a.id] })
      if (fileRef.current) fileRef.current.value = ''
      toast.success(t('docs.uploaded'))
    },
    onError: (err: Error) => toast.error(t(err instanceof ApiError ? err.key : 'err.generic')),
  })

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('docs.title')}</CardTitle>
        <CardDescription>{t('docs.rules')}</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-4">
        {required.length > 0 && (
          <div>
            <div className="mb-1 text-sm font-medium">{t('docs.required')}</div>
            <ul className="grid gap-1 text-sm">
              {required.map((i) => (
                <li key={i.kind} className="flex items-center justify-between gap-2">
                  <span>{t(`doc.${i.kind}`)}</span>
                  <span className={i.uploaded ? 'text-success' : 'font-medium text-destructive'}>{t(i.uploaded ? 'docs.received' : 'docs.missing')}</span>
                </li>
              ))}
            </ul>
          </div>
        )}
        {q.data?.length === 0 && <p className="text-sm text-muted-foreground">{t('docs.none')}</p>}
        <ul className="grid gap-2">
          {q.data?.map((d) => (
            <li key={d.id} className="flex flex-wrap items-center justify-between gap-2 rounded-md border p-2 text-sm">
              <div className="min-w-0">
                <div className="font-medium">{t(`doc.${d.kind}`)}</div>
                <div className="truncate text-xs text-muted-foreground">
                  {d.fileName} · {Math.ceil(d.sizeBytes / 1024)} KB · {formatDate(d.uploadedOn, i18n.language)}
                </div>
              </div>
              <div className="flex gap-3">
                <a className="text-sm underline-offset-4 hover:underline" href={api.documentUrl(a.id, d.id)}>{t('docs.download')}</a>
                {stage && d.stage === stage && (
                  <button type="button" className="text-sm text-destructive underline-offset-4 hover:underline" disabled={remove.isPending}
                    onClick={() => remove.mutate(d.id)} aria-label={t('docs.removeOf', { kind: t(`doc.${d.kind}`) })}>
                    {t('docs.remove')}
                  </button>
                )}
              </div>
            </li>
          ))}
        </ul>

        {stage && kinds.length > 0 && (
          <div className="grid gap-2 border-t pt-3">
            <div className="text-sm font-medium">{t(stage === 1 ? 'docs.stage1' : stage === 2 ? 'docs.stage2' : stage === 3 ? 'docs.stageFees' : 'docs.stage4')}</div>
            <Label htmlFor="doc-kind">{t('docs.kind')}</Label>
            <NativeSelect id="doc-kind" value={kind || kinds[0].kind} onChange={(e) => setKind(e.target.value)}>
              {kinds.map((k) => <option key={k.kind} value={k.kind}>{t(`doc.${k.kind}`)}</option>)}
            </NativeSelect>
            <Label htmlFor="doc-file">{t('docs.file')}</Label>
            <input id="doc-file" ref={fileRef} type="file" accept="application/pdf,image/jpeg,image/png"
              className="sr-only"
              onChange={(e) => {
                const f = e.target.files?.[0]
                if (f) upload.mutate(f)
              }} />
            {upload.isPending && <p className="text-xs text-muted-foreground">{t('docs.checking')}</p>}
            <div><Button variant="outline" size="sm" onClick={() => fileRef.current?.click()} disabled={upload.isPending}>{t('docs.upload')}</Button></div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}
