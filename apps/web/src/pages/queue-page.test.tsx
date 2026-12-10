import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderPage } from '@/test/render'
import { QueuePage } from './queue-page'

afterEach(() => vi.unstubAllGlobals())

const base = { parcelCadastralId: 'DIL-CRI-00123', workType: 'new', buildingUse: 'residential', floors: 1, grossAreaM2: 90 }
const clock = { article: 'x', limit: 30, unit: 'WORKING_DAYS', used: 0, due: '2026-12-30', ratio: 0 }

describe('QueuePage', () => {
  it('counts overdue items and hides applicant-owned ones under "MOP to act"', async () => {
    mockApi({
      'GET /officer/queue': [
        { ...base, id: '1', reference: 'LC-2026-0001', applicantName: 'Ana', status: 'SUBMITTED',
          clock: { ...clock, kind: 'COMPLETENESS_CHECK', owner: 'ADMINISTRATION', left: -2, overdue: true, paused: false } },
        { ...base, id: '2', reference: 'LC-2026-0002', applicantName: 'Bento', status: 'WAITING_APPLICANT',
          clock: { ...clock, kind: 'COMPLETENESS_CHECK', owner: 'ADMINISTRATION', left: 12, overdue: false, paused: true } },
      ],
    })
    renderPage(<QueuePage />)
    expect(await screen.findByText('LC-2026-0001')).toBeInTheDocument()
    expect(screen.queryByText('LC-2026-0002')).toBeNull()
    const overdueCard = screen.getAllByText('Overdue')[0].closest('[data-slot=card]') as HTMLElement
    expect(within(overdueCard).getByText('1')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'All' }))
    expect(screen.getByText('LC-2026-0002')).toBeInTheDocument()
  })
})
