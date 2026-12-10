import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderPage } from '@/test/render'
import { RulesPage } from './rules-page'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))
afterEach(() => { vi.unstubAllGlobals(); toast.error.mockReset() })

const settings = {
  consultedBodies: ['ANLA', 'FIRE', 'EDTL', 'BTL', 'CIVIL_PROTECTION'], opinionsBeforeDecision: 'NONE_BLOCK', bindingBodies: [],
  extensionGrantedBy: 'TECHNICIAN', extensionMaxMonths: 6, licenceClockFrom: 'TECHNICAL_DESIGNS', siteNoticeHolder: 'INITIALS',
  defaultWorksMonths: 12, maxWorksMonths: 120, lapseDeclaredBy: 'TECHNICIAN', inspectionCommittee: '',
  simplifiedSkipsPrelim: false, opinionSilence: 'FLAG', lateDesigns: 'FLAG', archiveNoticeDays: 10,
  worksExtensionGrantedBy: 'TECHNICIAN', enforcementDecidedBy: 'DIRECTOR', enforcementWorkingDays: true,
}
const v1 = { version: 1, settings, note: 'Initial settings', changedAt: '2026-11-19T00:00:00Z', byMe: false }

// A long form typed into under a full parallel run can take over the 5 s default.
vi.setConfig({ testTimeout: 15_000 })

describe('RulesPage (ADR 0016)', () => {
  it('saves a change as a new version, only with a reason', async () => {
    const calls = mockApi({ 'GET /rules': v1, 'GET /admin/rules/history': [v1],
      'POST /admin/rules': { ...v1, version: 2, byMe: true } })
    renderPage(<RulesPage />)
    await userEvent.click(await screen.findByLabelText('the application')) // Q7
    await userEvent.click(screen.getByRole('button', { name: 'Save as a new version' }))
    expect(toast.error).toHaveBeenCalledWith('Write the reasons first.')
    expect(calls.some((c) => c.key === 'POST /admin/rules')).toBe(false)

    await userEvent.type(screen.getByLabelText('Reason for the change (required)'), 'MOP letter, question 7')
    await userEvent.click(screen.getByRole('button', { name: 'Save as a new version' }))
    expect(calls.find((c) => c.key === 'POST /admin/rules')?.body).toEqual({
      settings: { ...settings, licenceClockFrom: 'APPLICATION' }, note: 'MOP letter, question 7' })
  })

  it('asks which bodies bind only when that option is chosen', async () => {
    mockApi({ 'GET /rules': v1, 'GET /admin/rules/history': [v1] })
    renderPage(<RulesPage />)
    expect(await screen.findAllByText('Version 1 · 19 Nov 2026')).toHaveLength(2) // in force + history
    expect(screen.getAllByLabelText('Fire service — fire safety')).toHaveLength(1) // only Q2's list
    await userEvent.click(screen.getByLabelText('An unfavourable opinion of these bodies allows only a refusal:'))
    expect(screen.getAllByLabelText('Fire service — fire safety')).toHaveLength(2)
  })

  it('asks for the notice days only when late designs are archived (question 6)', async () => {
    mockApi({ 'GET /rules': v1, 'GET /admin/rules/history': [v1] })
    renderPage(<RulesPage />)
    await screen.findAllByText('Version 1 · 19 Nov 2026')
    expect(screen.queryByLabelText('Working days of the last notice')).toBeNull()
    await userEvent.click(screen.getByLabelText('Last notice, then archived'))
    expect(screen.getByLabelText('Working days of the last notice')).toHaveValue(10)
    expect(screen.getByLabelText('Automatic (by the system)')).toBeInTheDocument() // question 12
  })
})
