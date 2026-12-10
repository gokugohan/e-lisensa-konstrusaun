import { useQuery } from '@tanstack/react-query'
import { FileDown } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { HELP_ROLES as ROLES, helpPdfUrl, type HelpRole as Role } from '@/lib/help'
import { Markdown } from '@/lib/markdown'
import { useSession } from '@/lib/session'
import { PageHeader } from '@/components/page-header'

/** The role manuals (owner's choice: an English draft first, inside the app), served by the API with their PDF. */
async function fetchManual(role: string): Promise<string> {
  const res = await fetch(`/api/public/help/${role}`)
  if (!res.ok) throw new Error(String(res.status))
  return res.text()
}

/** The signed-in user's own manual comes first. */
function useMyRole(): Role {
  const { isApplicant, isTechnician, isDirector, isBody, isLegalAdmin, isHeadOfService, isSystemAdmin } = useSession()
  return isTechnician ? 'technician' : isHeadOfService ? 'head' : isDirector ? 'director' : isBody ? 'body'
    : isLegalAdmin ? 'legal-admin' : isSystemAdmin ? 'system-admin' : isApplicant ? 'applicant' : 'public'
}

function DraftNotice() {
  const { t } = useTranslation()
  return <p className="rounded-md bg-warning/20 px-3 py-2 text-xs">{t('help.draft')}</p>
}

export function HelpPage() {
  const { role } = useParams()
  const { t } = useTranslation()
  const mine = useMyRole()

  const q = useQuery({ queryKey: ['help', role], queryFn: () => fetchManual(role!), enabled: !!role, retry: false })
  if (role) {
    if (q.isError) return <p className="text-sm text-destructive">{t('help.notFound')}</p>
    if (!q.data) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
    return (
      <div className="mx-auto grid max-w-3xl gap-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <Link to="/help" className="text-sm underline-offset-4 hover:underline">← {t('help.all')}</Link>
          <a href={helpPdfUrl(role)} download
            className="inline-flex items-center gap-2 rounded-md bg-primary px-3 py-1.5 text-sm text-primary-foreground hover:opacity-90">
            <FileDown className="size-4" aria-hidden />{t('help.pdf')}
          </a>
        </div>
        <DraftNotice />
        <article lang="en"><Markdown source={q.data} /></article>
      </div>
    )
  }

  const ordered = [mine, ...ROLES.filter((r) => r !== mine)]
  return (
    <div className="mx-auto grid max-w-3xl gap-4">
      <PageHeader eyebrow={t('nav.group.support')} title={t('nav.help')} description={t('help.lead')} />
      <DraftNotice />
      <div className="grid gap-3 sm:grid-cols-2">
        {ordered.map((r) => (
          <Link key={r} to={`/help/${r}`} className="block">
            <Card className={r === mine ? 'h-full border-primary' : 'h-full'}>
              <CardHeader>
                <CardTitle>{t(`help.role.${r}`)}</CardTitle>
                <CardDescription>{r === mine ? t('help.yours') : t(`help.roleHint.${r}`)}</CardDescription>
              </CardHeader>
              {r === mine && <CardContent className="text-xs text-muted-foreground">{t(`help.roleHint.${r}`)}</CardContent>}
            </Card>
          </Link>
        ))}
      </div>
    </div>
  )
}
