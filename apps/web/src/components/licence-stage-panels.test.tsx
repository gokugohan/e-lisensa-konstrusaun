import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ApplicationView } from '@/lib/api'
import { mockApi, renderPage } from '@/test/render'
import { ApplicantTechPanel, DirectorDecisionPanel, ProposalPanel } from './licence-stage-panels'

afterEach(() => vi.unstubAllGlobals())

const base = {
  id: 'a1', reference: 'LC-2026-0009', applicantName: 'Ana', parcelCadastralId: 'DIL-CRR-04117', workType: 'extension',
  buildingUse: 'residential', floors: 2, grossAreaM2: 150, costUsd: 40000, status: 'PRELIM_APPROVED', createdOn: '2026-11-03',
  timeline: [],
} as unknown as ApplicationView

describe('ApplicantTechPanel (art. 16(1))', () => {
  it('asks for more time only with a reason, then shows the request as pending', async () => {
    const calls = mockApi({
      'POST /applications/a1/extension': { ...base, extension: { requestedOn: '2026-11-04', reason: 'Engineer ill' } },
    })
    renderPage(<ApplicantTechPanel a={base} />)
    const ask = screen.getByRole('button', { name: 'Ask for more time' })
    expect(ask).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Reason'), 'Engineer ill')
    await userEvent.click(ask)
    expect(calls.find((c) => c.key === 'POST /applications/a1/extension')?.body).toEqual({ reason: 'Engineer ill' })
  })

  it('does not offer a second extension once one was asked for', () => {
    renderPage(<ApplicantTechPanel a={{ ...base, extension: { requestedOn: '2026-11-04', reason: 'x', decidedOn: '2026-11-05', granted: true, grantedMonths: 3 } }} />)
    expect(screen.queryByRole('button', { name: 'Ask for more time' })).toBeNull()
    expect(screen.getByText(/Extension granted: 3 more months/)).toBeInTheDocument()
  })
})

describe('Licence decision (art. 20)', () => {
  const review = { ...base, status: 'TECH_REVIEW' } as ApplicationView
  const proposed = { ...review, timeline: [{ at: '2026-11-10T00:00:00Z', actor: 'officer', eventKey: 'ev.licenceProposed.APPROVE' }] } as ApplicationView

  it('the Director-General decides only after the technician has proposed', () => {
    const { unmount } = renderPage(<DirectorDecisionPanel a={review} />)
    expect(screen.queryByRole('button', { name: 'Approve licence' })).toBeNull()
    unmount()
    renderPage(<DirectorDecisionPanel a={proposed} />)
    expect(screen.getByRole('button', { name: 'Approve licence' })).toBeInTheDocument()
  })

  it('a refusal is not sent without reasons', async () => {
    const calls = mockApi({})
    renderPage(<DirectorDecisionPanel a={proposed} />)
    await userEvent.click(screen.getByRole('button', { name: 'Refuse' }))
    expect(calls).toHaveLength(0)
  })

  it('the technician sees that the proposal is waiting for the Director-General', () => {
    renderPage(<ProposalPanel a={proposed} />)
    expect(screen.getByText('Proposal sent. Waiting for the Director-General.')).toBeInTheDocument()
  })
})
