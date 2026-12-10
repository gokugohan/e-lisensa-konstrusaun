import { screen } from '@testing-library/react'
import { mockApi, renderPage } from '@/test/render'
import { MinePage } from './mine-page'

afterEach(() => vi.unstubAllGlobals())

const item = (id: string, reference: string, status: string, owner?: string) => ({
  id, reference, status, applicantName: 'Ana Maria Ximenes', parcelCadastralId: 'DIL-CRR-04117',
  workType: 'extension', buildingUse: 'residential', floors: 2, grossAreaM2: 150,
  clock: owner ? { kind: 'COMPLETENESS', owner, article: 'DL 9/2022, art. 13.º(2)', limit: 30, unit: 'WORKING_DAYS',
    used: 3, left: 27, due: '2026-12-31', paused: false, overdue: false, ratio: 0.1 } : null,
})

describe('MinePage', () => {
  it('groups the applicant’s own applications by who must act', async () => {
    mockApi({ 'GET /applications': [
      item('a1', 'LC-2026-0001', 'DRAFT'),
      item('a2', 'LC-2026-0002', 'SUBMITTED', 'MOP'),
      item('a3', 'LC-2026-0003', 'REFUSED'),
      item('a4', 'LC-2026-0004', 'LICENCE_ISSUED', 'APPLICANT'), // must start works (art. 30)
    ] })
    renderPage(<MinePage />)
    expect(await screen.findByRole('link', { name: 'LC-2026-0001' })).toHaveAttribute('href', '/applications/a1')
    const headings = screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)
    expect(headings).toEqual(['Needs you', 'With MOP', 'Finished'])
    const needsYou = screen.getByRole('heading', { name: 'Needs you' }).parentElement!
    expect(needsYou).toHaveTextContent('LC-2026-0004')
  })

  it('says so when there is nothing yet', async () => {
    mockApi({ 'GET /applications': [] })
    renderPage(<MinePage />)
    expect(await screen.findByText('No applications yet.')).toBeInTheDocument()
  })
})
