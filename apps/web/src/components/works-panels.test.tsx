import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ApplicationView } from '@/lib/api'
import { mockApi, renderPage } from '@/test/render'
import { InspectionPanel, LapsePanel, WorksExtensionDecisionPanel, WorksPanel } from './works-panels'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))
afterEach(() => { vi.unstubAllGlobals(); toast.error.mockReset() })

const base = { id: 'a1', timeline: [], licenceNumber: 'LIC-2026-0001', licenceIssuedOn: '2026-11-19' }
const a = (status: string, works: object = {}) =>
  ({ ...base, status, works: { worksMonths: 12, lapseGround: false, ...works } }) as unknown as ApplicationView

describe('WorksPanel (art. 30)', () => {
  it('lets the holder record the start of works once the licence is issued', async () => {
    const calls = mockApi({ 'POST /applications/a1/works/start': a('WORKS', { startedOn: '2026-11-20' }) })
    renderPage(<WorksPanel a={a('LICENCE_ISSUED')} />)
    await userEvent.click(screen.getByRole('button', { name: 'Record start of works' }))
    expect(calls.some((c) => c.key === 'POST /applications/a1/works/start')).toBe(true)
  })

  it('while works are stopped, offers only to resume, and warns about the lapse', () => {
    renderPage(<WorksPanel a={a('WORKS', { startedOn: '2026-11-20', stoppedOn: '2026-12-01' })} />)
    expect(screen.getByText(/Works stopped since 01 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Works resumed' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /request final inspection/ })).toBeNull()
  })

  it('shows the corrections asked for by the inspection (art. 39)', () => {
    renderPage(<WorksPanel a={a('WORKS', { startedOn: '2026-11-20', inspection: {
      requestedOn: '2026-12-01', result: 'CORRECTIONS', note: 'Handrail missing' } })} />)
    expect(screen.getByText(/Handrail missing/)).toBeInTheDocument()
  })
})

describe('InspectionPanel (arts. 38-39)', () => {
  it('asks for a date and the committee first', async () => {
    const calls = mockApi({ 'POST /officer/applications/a1/inspection/schedule': a('INSPECTION_REQUESTED') })
    renderPage(<InspectionPanel a={a('INSPECTION_REQUESTED', { inspection: { requestedOn: '2026-12-01' } })} />)
    expect(screen.getByRole('button', { name: 'Schedule' })).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Inspection date'), '2026-12-28')
    await userEvent.type(screen.getByLabelText('Committee (who inspects)'), 'Eng. T. (MOP)')
    await userEvent.click(screen.getByRole('button', { name: 'Schedule' }))
    expect(calls.find((c) => c.key === 'POST /officer/applications/a1/inspection/schedule')?.body)
      .toEqual({ date: '2026-12-28', committee: 'Eng. T. (MOP)' })
  })

  it('will not ask for corrections without reasons', async () => {
    const calls = mockApi({})
    renderPage(<InspectionPanel a={a('INSPECTION_REQUESTED', { inspection: {
      requestedOn: '2026-12-01', scheduledFor: '2026-12-28', committee: 'Eng. T. (MOP)' } })} />)
    await userEvent.click(screen.getByRole('button', { name: 'Corrections needed' }))
    expect(calls.some((c) => c.key.startsWith('POST'))).toBe(false)
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
  })
})

describe('LapsePanel (art. 30)', () => {
  it('appears only when the server reports a ground, and needs reasons', async () => {
    const rules = { version: 1, note: '', changedAt: '2026-11-19T00:00:00Z', byMe: false,
      settings: { lapseDeclaredBy: 'TECHNICIAN', inspectionCommittee: '' } }
    mockApi({ 'GET /rules': rules })
    const { unmount } = renderPage(<LapsePanel a={a('LICENCE_ISSUED')} />)
    expect(screen.queryByText('Declare the licence lapsed')).toBeNull()
    unmount()
    const calls = mockApi({ 'GET /rules': rules })
    renderPage(<LapsePanel a={a('LICENCE_ISSUED', { lapseGround: true })} />)
    expect(await screen.findByText('Declare the licence lapsed')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Declare lapsed' }))
    expect(calls.filter((c) => c.key.startsWith('POST')).length).toBe(0)
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
  })

  it('is not offered to the Director-General while the settings give it to the technician (question 12)', async () => {
    const calls = mockApi({ 'GET /rules': { version: 1, note: '', changedAt: '2026-11-19T00:00:00Z', byMe: false,
      settings: { lapseDeclaredBy: 'TECHNICIAN', inspectionCommittee: '' } } })
    renderPage(<LapsePanel a={a('LICENCE_ISSUED', { lapseGround: true })} director />)
    await vi.waitFor(() => expect(calls.some((c) => c.key === 'GET /rules')).toBe(true))
    expect(screen.queryByText('Declare the licence lapsed')).toBeNull()
  })
})

describe('Works-period extension (art. 30, question 15)', () => {
  const rules = { version: 1, note: '', changedAt: '2026-11-19T00:00:00Z', byMe: false,
    settings: { worksExtensionGrantedBy: 'TECHNICIAN', lapseDeclaredBy: 'TECHNICIAN', inspectionCommittee: '' } }

  it('lets the holder ask once, with a reason', async () => {
    const calls = mockApi({ 'GET /rules': rules, 'POST /applications/a1/works/extension': a('WORKS') })
    renderPage(<WorksPanel a={a('WORKS', { startedOn: '2026-11-20' })} />)
    expect(screen.getByRole('button', { name: 'Ask for more time' })).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Reason'), 'Rainy season')
    await userEvent.click(screen.getByRole('button', { name: 'Ask for more time' }))
    expect(calls.find((c) => c.key === 'POST /applications/a1/works/extension')?.body).toEqual({ reason: 'Rainy season' })
  })

  it('offers the officer at most half the works period', async () => {
    mockApi({ 'GET /rules': rules })
    renderPage(<WorksExtensionDecisionPanel a={a('WORKS', { worksMonths: 12, extension: { requestedOn: '2026-12-01', reason: 'Rain' } })} />)
    expect(await screen.findByLabelText('Months to add (at most 6)')).toHaveAttribute('max', '6')
  })
})
