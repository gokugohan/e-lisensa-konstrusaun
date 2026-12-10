import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { api, ApiError } from '@/lib/api'
import { formatDate } from '@/lib/format'

/**
 * Public licence check (R11), reached from the QR code on the licence and the site notice. No login.
 * Shows the holder's initials only (rule 6).
 */
export function VerifyPage() {
  const { t, i18n } = useTranslation()
  const { number = '' } = useParams()
  const navigate = useNavigate()
  const [input, setInput] = useState(number)
  const q = useQuery({ queryKey: ['verify', number], queryFn: () => api.verifyLicence(number), enabled: !!number, retry: false })
  const notFound = q.error instanceof ApiError && q.error.status === 404

  return (
    <div className="mx-auto grid max-w-xl gap-6">
      <Card>
        <CardHeader>
          <CardTitle>{t('nav.verify')}</CardTitle>
          <CardDescription>{t('verify.lead')}</CardDescription>
        </CardHeader>
        <CardContent>
          <form className="flex flex-wrap items-end gap-2" onSubmit={(e) => { e.preventDefault(); if (input.trim()) void navigate(`/verify/${encodeURIComponent(input.trim())}`) }}>
            <div className="grid flex-1 gap-1">
              <Label htmlFor="licence-number">{t('verify.number')}</Label>
              <Input id="licence-number" value={input} onChange={(e) => setInput(e.target.value)} placeholder="LIC-2026-0001" />
            </div>
            <Button type="submit">{t('verify.btn')}</Button>
          </form>
        </CardContent>
      </Card>

      {notFound && <p className="text-sm text-destructive">{t('verify.notFound')}</p>}
      {q.data && (
        <Card className={q.data.state === 'VALID' || q.data.state === 'COMPLETED' ? 'border-success' : 'border-destructive'}>
          <CardHeader>
            <div className="flex flex-wrap items-center gap-2">
              <CardTitle className="font-mono">{q.data.licenceNumber}</CardTitle>
              <Badge variant={q.data.state === 'VALID' || q.data.state === 'COMPLETED' ? 'outline' : 'destructive'}>
                {q.data.state === 'VALID' ? t('verify.valid')
                  : q.data.state === 'COMPLETED' && q.data.useLicenceNumber ? t('verify.completed', { n: q.data.useLicenceNumber })
                  : t('verify.invalid', { state: t(`status.${q.data.state}`) })}
              </Badge>
            </div>
          </CardHeader>
          <CardContent>
            <dl className="grid gap-2 text-sm">
              {([
                [t('verify.holder'), q.data.holderInitials],
                [t('f.cadastral'), q.data.parcelCadastralId],
                [t('f.workType'), t(`work.${q.data.workType}`)],
                [t('f.use'), t(`use.${q.data.buildingUse}`)],
                [t('verify.issuedOn'), formatDate(q.data.issuedOn, i18n.language)],
              ] as const).map(([k, v]) => (
                <div key={k} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] gap-2">
                  <dt className="text-muted-foreground">{k}</dt>
                  <dd>{v}</dd>
                </div>
              ))}
            </dl>
            {q.data.licenceSha256 && (
              <div className="mt-4 grid gap-1 border-t pt-3 text-xs">
                <div className="text-muted-foreground">{t('verify.fingerprint')}</div>
                <code className="break-all">{q.data.useLicenceSha256 ?? q.data.licenceSha256}</code>
                <p className="text-muted-foreground">{t('verify.fingerprintHelp')}</p>
              </div>
            )}
          </CardContent>
        </Card>
      )}
    </div>
  )
}
