import { screen, waitFor, within } from '@testing-library/react'
import { mockApi, renderPage } from '@/test/render'
import { DashboardPage } from './dashboard-page'

afterEach(() => vi.unstubAllGlobals())

const clock = { kind: 'COMPLETENESS_CHECK', article: 'x', limit: 30, unit: 'WORKING_DAYS', used: 0, due: '2026-12-30', ratio: 0, owner: 'ADMINISTRATION', paused: false }
const item = (id: string, status: string, c: object | undefined) => ({ id, reference: `LC-2026-000${id}`, applicantName: 'X', parcelCadastralId: 'DIL-DAL-00001',
  workType: 'new', buildingUse: 'residential', floors: 1, grossAreaM2: 90, status, clock: c })

describe('Dashboard (staff start page)', () => {
  it('a technician sees cases by stage, the deadlines split by status, and no raw keys', async () => {
    mockApi({
      'GET /me': { subject: 's', displayName: 'Tina Demo', roles: ['mop-technician'] },
      'GET /officer/queue': [
        item('1', 'SUBMITTED', { ...clock, left: -1, overdue: true }),
        item('2', 'SUBMITTED', { ...clock, left: 3, overdue: false }),
        item('3', 'WORKS', { ...clock, left: 20, overdue: false }),
      ],
      'GET /enforcement': [], 'GET /inspector/agenda': [], 'GET /notifications': [],
    })
    const { container } = renderPage(<DashboardPage />, { path: '/dashboard' })
    const stage = (await screen.findAllByRole('table', { hidden: true }))[0]
    await waitFor(() => expect(within(stage).getByText('Check and opinions').closest('tr')).toHaveTextContent('2 case(s)'))
    expect(within(stage).getByText('Works and inspection').closest('tr')).toHaveTextContent('1 case(s)')
    const deadlines = screen.getAllByRole('table', { hidden: true })[1]
    expect(within(deadlines).getByText('Overdue').closest('tr')).toHaveTextContent('1 case(s)')
    expect(within(deadlines).getByText('Due within 5 days').closest('tr')).toHaveTextContent('1 case(s)')
    expect(within(deadlines).getByText('On track').closest('tr')).toHaveTextContent('1 case(s)')
    expect(container.textContent).not.toMatch(/(?<![\w.])(dash|enf|case|nav)\.[A-Za-z_]{2,}/)
  })

  it('the head of service sees enforcement only (no licensing queue is asked for)', async () => {
    const calls = mockApi({
      'GET /me': { subject: 's', displayName: 'Hana', roles: ['head-of-service'] },
      'GET /enforcement': [{ id: 'e1', status: 'STOP_ORDERED', appeals: [{ outcome: 'PENDING' }] }], 'GET /notifications': [],
    })
    renderPage(<DashboardPage />, { path: '/dashboard' })
    expect(await screen.findByText('Stop orders to confirm')).toBeInTheDocument()
    expect(screen.queryByText('Cases by stage')).toBeNull()
    expect(calls.some((c) => c.key === 'GET /officer/queue')).toBe(false)
  })
})
