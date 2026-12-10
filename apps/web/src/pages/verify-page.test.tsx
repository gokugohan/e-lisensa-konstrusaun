import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import i18n from '@/lib/i18n'
import { mockApi } from '@/test/render'
import { VerifyPage } from './verify-page'

afterEach(() => vi.unstubAllGlobals())

function at(path: string) {
  void i18n.changeLanguage('en')
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>
        <Routes><Route path="/verify/:number" element={<VerifyPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('VerifyPage (R11, public)', () => {
  it('shows a valid licence with the holder’s initials only', async () => {
    mockApi({ 'GET /public/licences/LIC-2026-0001': {
      licenceNumber: 'LIC-2026-0001', state: 'VALID', holderInitials: 'A. M. X.', parcelCadastralId: 'DIL-CRR-04117',
      workType: 'extension', buildingUse: 'residential', issuedOn: '2026-11-19', licenceSha256: 'ab12'.repeat(16) } })
    at('/verify/LIC-2026-0001')
    expect(await screen.findByText('Valid licence')).toBeInTheDocument()
    expect(screen.getByText('A. M. X.')).toBeInTheDocument()
    expect(screen.getByText('ab12'.repeat(16))).toBeInTheDocument() // fingerprint of the archived PDF
  })

  it('says when a lapsed licence is no longer valid', async () => {
    mockApi({ 'GET /public/licences/LIC-2026-0002': {
      licenceNumber: 'LIC-2026-0002', state: 'LAPSED', holderInitials: 'B. C.', parcelCadastralId: 'DIL-CRR-04118',
      workType: 'new', buildingUse: 'residential', issuedOn: '2025-01-10' } })
    at('/verify/LIC-2026-0002')
    expect(await screen.findByText(/No longer valid/)).toBeInTheDocument()
  })

  it('says so when the number is unknown', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ detail: 'err.licenceNotFound' }), { status: 404 })))
    at('/verify/LIC-1999-9999')
    expect(await screen.findByText('No licence found with that number.')).toBeInTheDocument()
  })
})
