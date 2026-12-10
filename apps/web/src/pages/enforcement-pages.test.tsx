import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import i18n from '@/lib/i18n'
import { mockApi } from '@/test/render'
import { EnforcementCasePage, StopOrderStatusPage } from './enforcement-pages'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))
afterEach(() => { vi.unstubAllGlobals(); toast.error.mockReset() })
vi.setConfig({ testTimeout: 15_000 })

function at(path: string, route: string, el: React.ReactElement) {
  void i18n.changeLanguage('en')
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}><Routes><Route path={route} element={el} /></Routes></MemoryRouter>
    </QueryClientProvider>,
  )
}

const base = {
  id: 'e1', reference: 'EMB-2026-0001', parcelCadastralId: 'DIL-DAL-03044', location: 'Bairro Pite', finding: 'NOT_AS_APPROVED',
  description: 'Second floor', status: 'STOP_ORDERED', stopOrderOn: '2026-11-19', confirmDueOn: '2026-11-30',
  decidedBy: 'DIRECTOR', fines: [], measures: [], notifications: [], appeals: [], timeline: [{ at: '2026-11-19T00:00:00Z', actor: 'officer', eventKey: 'enf.ev.stopOrdered', note: 'NOT_AS_APPROVED' }],
}
const me = (roles: string[]) => ({ subject: 's', displayName: 'X', roles })

describe('Enforcement case (Law 1/2025)', () => {
  it('the head of service confirms the stop order (art. 5(3))', async () => {
    const calls = mockApi({ 'GET /me': me(['head-of-service']), 'GET /enforcement/e1': base,
      'POST /enforcement/e1/confirm': { ...base, status: 'CONFIRMED', decisionDueOn: '2027-02-19' } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    expect(await screen.findByText('Works not as approved', { selector: 'p' })).toBeInTheDocument() // timeline note translated
    await userEvent.click(await screen.findByRole('button', { name: 'Confirm embargo' }))
    expect(calls.some((c) => c.key === 'POST /enforcement/e1/confirm')).toBe(true)
  })

  it('a technician sees the order but cannot confirm it', async () => {
    mockApi({ 'GET /me': me(['mop-technician']), 'GET /enforcement/e1': base })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    expect(await screen.findByText('Confirm by 30 Nov 2026', { exact: false })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Confirm embargo' })).toBeNull()
  })

  it('the decision needs reasons (art. 7)', async () => {
    const calls = mockApi({ 'GET /me': me(['director-general']),
      'GET /enforcement/e1': { ...base, status: 'CONFIRMED', decisionDueOn: '2027-02-19' } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    await userEvent.type(await screen.findByLabelText('Deadline for the offender'), '2027-03-01')
    await userEvent.click(screen.getByRole('button', { name: 'Record decision' }))
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
    expect(calls.some((c) => c.key.startsWith('POST'))).toBe(false)
  })
})

describe('Law 1/2025 measures', () => {
  it('the head of service can refuse to confirm, only with reasons (art. 5(5))', async () => {
    const calls = mockApi({ 'GET /me': me(['head-of-service']), 'GET /enforcement/e1': base,
      'POST /enforcement/e1/not-confirm': { ...base, status: 'NOT_CONFIRMED', notConfirmedNote: 'x' } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Do not confirm' }))
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
    await userEvent.type(screen.getByLabelText('Reasons (if not confirming)'), 'Within the approved design')
    await userEvent.click(screen.getByRole('button', { name: 'Do not confirm' }))
    expect(calls.find((c) => c.key === 'POST /enforcement/e1/not-confirm')?.body).toEqual({ note: 'Within the approved design' })
  })

  it('a transitional stay asks for the four conditions of art. 13(4) and an end date', async () => {
    const calls = mockApi({ 'GET /me': me(['head-of-service']), 'GET /enforcement/e1': { ...base, status: 'CONFIRMED', decisionDueOn: '2027-02-19' },
      'POST /enforcement/e1/measures': { ...base, status: 'CONFIRMED' } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    await userEvent.selectOptions(await screen.findByLabelText('Measure'), 'TRANSITIONAL_STAY')
    for (const c of ['Finished before 13 Mar 2025', 'Minimum safety and health conditions', 'The family has no means to move',
      'No risk to people, environment or public interest']) await userEvent.click(screen.getByLabelText(c))
    await userEvent.type(screen.getByLabelText('May stay until (5 years at most)'), '2030-11-01')
    await userEvent.type(screen.getByLabelText('Reasons (required)', { selector: '#m-reasons' }), 'Family home')
    await userEvent.click(screen.getByRole('button', { name: 'Order the measure' }))
    expect(calls.find((c) => c.key === 'POST /enforcement/e1/measures')?.body).toEqual({ kind: 'TRANSITIONAL_STAY',
      reasons: 'Family home', options: ['BUILT_BEFORE_LAW', 'SAFE', 'NO_MEANS', 'NO_RISK'], until: '2030-11-01' })
  })
})

describe('Public stop-order status', () => {
  it('shows the status without names', async () => {
    mockApi({ 'GET /public/stop-orders/EMB-2026-0001': { reference: 'EMB-2026-0001', status: 'CONFIRMED',
      parcelCadastralId: 'DIL-DAL-03044', finding: 'NO_LICENCE', stopOrderOn: '2026-11-19' } })
    at('/stop-orders/EMB-2026-0001', '/stop-orders/:reference', <StopOrderStatusPage />)
    expect(await screen.findByText('Works must be stopped. The stop order is confirmed.')).toBeInTheDocument()
    expect(screen.getByText('Works without a licence')).toBeInTheDocument()
  })
})

describe('Report, notices and appeals (Law 1/2025 arts. 4, 5, 15)', () => {
  it('art5_6_theInspectorRecordsWhoWasNotified_andIsWarnedUntilTheOwnerIs', async () => {
    const calls = mockApi({ 'GET /me': me(['mop-technician']), 'GET /enforcement/e1': base,
      'POST /enforcement/e1/notifications': { ...base, notifications: [{ id: 'n1', party: 'OWNER', recipient: 'Joao Belo', notifiedOn: '2026-11-19', how: 'REGISTERED_MAIL' }] } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    expect(await screen.findByText(/property owner has not been notified yet/)).toBeInTheDocument()
    await userEvent.type(await screen.findByLabelText('Name of the person who received it'), 'Joao Belo')
    await userEvent.selectOptions(screen.getByLabelText('How'), 'REGISTERED_MAIL')
    await userEvent.click(screen.getByRole('button', { name: 'Record notice' }))
    const post = calls.find((c) => c.key === 'POST /enforcement/e1/notifications')!.body as Record<string, unknown>
    expect(post).toMatchObject({ party: 'OWNER', recipient: 'Joao Belo', how: 'REGISTERED_MAIL' })
    expect(await screen.findByText(/Registered mail/, { selector: 'div' })).toBeInTheDocument()
    expect(screen.queryByText(/property owner has not been notified yet/)).toBeNull()
  })

  it('art15_onlyTheHeadOfServiceRecordsTheOutcome_withReasons', async () => {
    const withAppeal = { ...base, appeals: [{ id: 'a1', kind: 'HIERARCHICAL_APPEAL', against: 'The decision to correct the works', filedOn: '2026-11-19', outcome: 'PENDING' }] }
    const calls = mockApi({ 'GET /me': me(['head-of-service']), 'GET /enforcement/e1': withAppeal,
      'POST /enforcement/appeals/a1/outcome': { ...withAppeal, appeals: [{ ...withAppeal.appeals[0], outcome: 'REJECTED', decisionNote: 'No grounds' }] } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    const record = await screen.findByRole('button', { name: 'Record outcome' })
    expect(record).toBeDisabled() // reasons first
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'REJECTED')
    await userEvent.type(screen.getAllByPlaceholderText('Reasons (required)')[0], 'No grounds')
    await userEvent.click(record)
    expect(calls.find((c) => c.key === 'POST /enforcement/appeals/a1/outcome')!.body).toEqual({ outcome: 'REJECTED', note: 'No grounds' })
  })

  it('a technician sees the appeal but cannot decide it', async () => {
    mockApi({ 'GET /me': me(['mop-technician']), 'GET /enforcement/e1': { ...base,
      appeals: [{ id: 'a1', kind: 'COMPLAINT', against: 'The stop order', filedOn: '2026-11-19', outcome: 'PENDING' }] } })
    at('/enforcement/e1', '/enforcement/:id', <EnforcementCasePage />)
    expect(await screen.findByText('The stop order')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Record outcome' })).toBeNull()
  })
})
