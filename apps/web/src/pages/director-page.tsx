import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ClockBadge } from '@/components/clock-badge'
import { EmptyList, ListCard, matches, SearchBox, Th } from '@/components/list-toolbar'
import { PageHeader } from '@/components/page-header'
import { Table, TableBody, TableCell, TableHeader, TableRow } from '@/components/ui/table'
import { api, ApiError } from '@/lib/api'

/** The Director-General's decisions to sign (DL 9/2022 art. 20), most urgent first. Polls every 60 s. */
export function DirectorPage() {
  const { t } = useTranslation()
  const [search, setSearch] = useState('')
  const q = useQuery({ queryKey: ['director-queue'], queryFn: () => api.directorQueue(), refetchInterval: 60_000 })

  if (q.isPending) return <p className="text-sm text-muted-foreground">{t('web.loading')}</p>
  if (q.isError) return <p className="text-sm text-destructive">{t(q.error instanceof ApiError ? q.error.key : 'err.generic')}</p>
  const shown = q.data.filter((i) => matches(search, i.reference, i.applicantName, i.parcelCadastralId))

  return (
    <div className="grid gap-6">
      <PageHeader eyebrow={t('nav.group.work')} title={t('nav.director')} description={t('director.lead')} />
      <ListCard toolbar={<SearchBox value={search} onChange={setSearch} placeholder={t('queue.search')} />}
        footer={t('queue.count', { n: shown.length, total: q.data.length })}>
        {shown.length === 0 ? <EmptyList text={t(search.trim() ? 'queue.noMatch' : 'director.empty')} /> : (
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow className="hover:bg-transparent">
                <Th>{t('col.id')}</Th><Th>{t('col.applicant')}</Th><Th>{t('col.parcel')}</Th><Th>{t('col.work')}</Th><Th>{t('col.clock')}</Th>
              </TableRow>
            </TableHeader>
            <TableBody>
              {shown.map((i) => (
                <TableRow key={i.id}>
                  <TableCell className="px-4 py-3 font-medium">
                    <Link className="text-primary underline-offset-4 hover:underline" to={`/director/applications/${i.id}`}>{i.reference}</Link>
                  </TableCell>
                  <TableCell className="px-4 py-3">{i.applicantName}</TableCell>
                  <TableCell className="px-4 py-3 font-mono text-xs">{i.parcelCadastralId}</TableCell>
                  <TableCell className="px-4 py-3 text-muted-foreground">{t(`work.${i.workType}`)} · {i.floors} · {i.grossAreaM2} m²</TableCell>
                  <TableCell className="px-4 py-3"><ClockBadge clock={i.clock} /></TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </ListCard>
    </div>
  )
}
