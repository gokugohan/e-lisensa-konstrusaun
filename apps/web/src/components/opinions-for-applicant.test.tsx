import { screen } from '@testing-library/react'
import type { ApplicationView } from '@/lib/api'
import { mockApi, renderPage } from '@/test/render'
import { OpinionsForApplicant } from './opinions-for-applicant'

afterEach(() => vi.unstubAllGlobals())

describe('OpinionsForApplicant (art. 15, transparency)', () => {
  it('shows each body’s opinion with its reasons, and pending ones', async () => {
    mockApi({ 'GET /applications/a1/opinions': [
      { id: 'c1', body: 'ANLA', sentOn: '2026-11-03', answeredOn: '2026-11-20', result: 'CONDITIONAL', note: 'Drainage plan needed' },
      { id: 'c2', body: 'FIRE', sentOn: '2026-11-03' },
    ] })
    renderPage(<OpinionsForApplicant a={{ id: 'a1', status: 'CONSULTATIONS' } as unknown as ApplicationView} />)
    expect(await screen.findByText('Drainage plan needed')).toBeInTheDocument()
    expect(screen.getByText(/Favourable with conditions/)).toBeInTheDocument()
    expect(screen.getByText('Fire service — fire safety')).toBeInTheDocument()
  })
})
