import { useTranslation } from 'react-i18next'
import { PageHeader } from '@/components/page-header'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Table, TableBody, TableCell, TableHeader, TableRow } from '@/components/ui/table'
import { Th } from '@/components/list-toolbar'

/**
 * Privacy and cookies (ADR 0033): exactly what the site stores and why. Only essential items exist today, so there is
 * a notice and no consent request; adding analytics or anything optional would need real opt-in consent first.
 * Keep this list in step with the code (cookie names, storage keys).
 */
const ITEMS: { name: string; where: 'cookie' | 'storage' | 'idb' | 'cache'; key: string }[] = [
  { name: 'JSESSIONID', where: 'cookie', key: 'session' },
  { name: 'XSRF-TOKEN', where: 'cookie', key: 'xsrf' },
  { name: 'AUTH_SESSION_ID, KEYCLOAK_SESSION, KEYCLOAK_IDENTITY', where: 'cookie', key: 'keycloak' },
  { name: 'elisensa.lang', where: 'storage', key: 'lang' },
  { name: 'elisensa.theme', where: 'storage', key: 'theme' },
  { name: 'elisensa.sidebar', where: 'storage', key: 'sidebar' },
  { name: 'elisensa.notice', where: 'storage', key: 'notice' },
  { name: 'elisensa.cache.*', where: 'storage', key: 'offline' },
  { name: 'elisensa-outbox', where: 'idb', key: 'outbox' },
  { name: 'elisensa-shell-v1', where: 'cache', key: 'shell' },
]

export function PrivacyPage() {
  const { t } = useTranslation()
  return (
    <div className="mx-auto grid max-w-5xl gap-6">
      <PageHeader title={t('privacy.title')} description={t('privacy.lead')} />
      <Card>
        <CardHeader>
          <CardTitle>{t('privacy.whatTitle')}</CardTitle>
          <CardDescription>{t('privacy.whatLead')}</CardDescription>
        </CardHeader>
        <CardContent className="px-0">
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow className="hover:bg-transparent"><Th>{t('privacy.col.name')}</Th><Th>{t('privacy.col.type')}</Th><Th>{t('privacy.col.purpose')}</Th><Th>{t('privacy.col.duration')}</Th></TableRow>
            </TableHeader>
            <TableBody>
              {ITEMS.map((i) => (
                <TableRow key={i.name}>
                  <TableCell className="whitespace-normal px-4 py-3 font-mono text-xs">{i.name}</TableCell>
                  <TableCell className="px-4 py-3 text-xs">{t(`privacy.type.${i.where}`)}</TableCell>
                  <TableCell className="min-w-64 whitespace-normal px-4 py-3 text-sm">{t(`privacy.item.${i.key}.purpose`)}</TableCell>
                  <TableCell className="whitespace-normal px-4 py-3 text-xs text-muted-foreground">{t(`privacy.item.${i.key}.duration`)}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </CardContent>
      </Card>
      <div className="grid gap-4 md:grid-cols-2">
        {['none', 'data', 'control', 'future'].map((k) => (
          <Card key={k}>
            <CardHeader><CardTitle className="text-base">{t(`privacy.${k}.title`)}</CardTitle></CardHeader>
            <CardContent className="text-sm leading-relaxed text-muted-foreground">{t(`privacy.${k}.body`)}</CardContent>
          </Card>
        ))}
      </div>
      <p className="text-xs text-muted-foreground">{t('disc.draft')}</p>
    </div>
  )
}
