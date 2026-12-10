import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ApplicationView } from '@/lib/api'
import { mockApi, renderPage } from '@/test/render'
import { FeesPanel, LicencePanel } from './fees-panels'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))
afterEach(() => { vi.unstubAllGlobals(); toast.error.mockReset() })

const a = { id: 'a1', status: 'LICENCE_APPROVED', timeline: [] } as unknown as ApplicationView
const notice = { paymentReference: 'MOP-LC-2026-0001', items: { appraisal: 25, licence: 225, inspection: 40 },
  totalUsd: 290, guaranteeUsd: 0, illustrative: true, issuedOn: '2026-11-19' }

describe('FeesPanel (arts. 24, 29)', () => {
  it('shows the illustrative notice with its reference, and lets the applicant declare payment', async () => {
    const calls = mockApi({ 'GET /applications/a1/fees': notice, 'POST /applications/a1/fees/declare': { ...notice, declaredOn: '2026-11-20' } })
    renderPage(<FeesPanel a={a} officer={false} />)
    expect(await screen.findByText('ILLUSTRATIVE')).toBeInTheDocument()
    expect(screen.getByText('MOP-LC-2026-0001')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'I have paid' }))
    expect(calls.some((c) => c.key === 'POST /applications/a1/fees/declare')).toBe(true)
  })

  it('the officer cannot reject a receipt without reasons', async () => {
    const calls = mockApi({ 'GET /applications/a1/fees': { ...notice, declaredOn: '2026-11-20' } })
    renderPage(<FeesPanel a={a} officer />)
    await userEvent.click(await screen.findByRole('button', { name: 'Reject receipt' }))
    expect(calls.some((c) => c.key.startsWith('POST'))).toBe(false)
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
  })
})

describe('LicencePanel (arts. 26, 27)', () => {
  it('offers the licence and the site notice once issued', () => {
    renderPage(<LicencePanel a={{ ...a, status: 'LICENCE_ISSUED', licenceNumber: 'LIC-2026-0001', licenceIssuedOn: '2026-11-19' }} />)
    expect(screen.getByRole('link', { name: 'Licence (PDF)' })).toHaveAttribute('href', '/api/applications/a1/licence.pdf')
    expect(screen.getByRole('link', { name: 'Site notice (PDF)' })).toHaveAttribute('href', '/api/applications/a1/site-notice.pdf')
  })
})
