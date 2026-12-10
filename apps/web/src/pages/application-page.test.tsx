import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import i18n from '@/lib/i18n'
import { mockApi } from '@/test/render'
import { ApplicationPage } from './application-page'

afterEach(() => vi.unstubAllGlobals())

const a = {
  id: 'a1', reference: 'LC-2026-0001', applicantName: 'Ana Maria Ximenes', parcelCadastralId: 'DIL-DAL-03044',
  workType: 'extension', buildingUse: 'residential', floors: 2, grossAreaM2: 150, costUsd: 40000, regime: 'FULL',
  status: 'WORKS', createdOn: '2026-11-03', timeline: [], licenceNumber: 'LIC-2026-0001', licenceIssuedOn: '2026-11-03',
  works: { worksMonths: 12, startedOn: '2026-11-04', lapseGround: false },
}

function at() {
  void i18n.changeLanguage('en')
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={['/applications/a1']}><Routes><Route path="/applications/:id" element={<ApplicationPage />} /></Routes></MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ApplicationPage under a stop order (Law 1/2025 art. 4)', () => {
  it('says the works must stop, links the public status, and offers no works actions', async () => {
    mockApi({ 'GET /applications/a1': { ...a, embargoReference: 'EMB-2026-0001', embargoedOn: '2026-11-19' },
      'GET /applications/a1/documents': [], 'GET /rules': { version: 1, settings: {}, note: '', changedAt: '', byMe: false } })
    at()
    expect(await screen.findByRole('alert')).toHaveTextContent('Stop order EMB-2026-0001: the works must stop')
    expect(screen.getByRole('link', { name: "See the stop order's status" })).toHaveAttribute('href', '/stop-orders/EMB-2026-0001')
    expect(screen.queryByRole('button', { name: /request final inspection/ })).toBeNull()
  })

  it('shows the works actions when there is no stop order', async () => {
    mockApi({ 'GET /applications/a1': a, 'GET /applications/a1/documents': [], 'GET /applications/a1/checklist': [],
      'GET /document-kinds': [], 'GET /rules': { version: 1, settings: {}, note: '', changedAt: '', byMe: false } })
    at()
    expect(await screen.findByRole('button', { name: /request final inspection/ })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).toBeNull()
  })
})
