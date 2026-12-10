import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ApplicationView } from '@/lib/api'
import { mockApi, renderPage } from '@/test/render'
import { DraftSubmitPanel } from './draft-submit-panel'

afterEach(() => vi.unstubAllGlobals())

const a = { id: 'a1', status: 'DRAFT', timeline: [] } as unknown as ApplicationView

describe('DraftSubmitPanel (art. 10(2))', () => {
  it('cannot submit while stage-1 documents are missing, and says how many', async () => {
    mockApi({ 'GET /applications/a1/checklist': [
      { kind: 'idCard', stage: 1, uploaded: true },
      { kind: 'prelimDrawings', stage: 1, uploaded: false },
      { kind: 'architecture', stage: 2, uploaded: false }, // later stage: does not block
    ] })
    renderPage(<DraftSubmitPanel a={a} />)
    expect(await screen.findByText('1 documents are still missing. See the list under Documents.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Submit application' })).toBeDisabled()
  })

  it('submits once the checklist is complete', async () => {
    const calls = mockApi({
      'GET /applications/a1/checklist': [{ kind: 'idCard', stage: 1, uploaded: true }],
      'POST /applications/a1/submit': { ...a, status: 'SUBMITTED' },
    })
    renderPage(<DraftSubmitPanel a={a} />)
    const btn = await screen.findByRole('button', { name: 'Submit application' })
    await vi.waitFor(() => expect(btn).toBeEnabled())
    await userEvent.click(btn)
    expect(calls.some((c) => c.key === 'POST /applications/a1/submit')).toBe(true)
  })
})
