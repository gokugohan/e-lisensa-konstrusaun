import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderPage } from '@/test/render'
import { BodyPage } from './body-page'

afterEach(() => vi.unstubAllGlobals())

const open = {
  id: 'c1', body: 'FIRE', reference: 'LC-2026-0007', parcelCadastralId: 'DIL-CRR-04117', workType: 'extension',
  buildingUse: 'residential', floors: 2, grossAreaM2: 150, description: 'Andar daruak', sentOn: '2026-11-03',
  clock: { kind: 'EXTERNAL_OPINION', article: 'x', owner: 'EXTERNAL_BODY', limit: 30, unit: 'WORKING_DAYS', used: 4, left: 26,
    due: '2026-12-18', paused: false, overdue: false, ratio: 0.13 },
}

describe('BodyPage (art. 15 external opinions)', () => {
  it('shows the works but nothing that identifies the applicant', async () => {
    mockApi({ 'GET /body/consultations': [open] })
    renderPage(<BodyPage />)
    expect(await screen.findByText('LC-2026-0007')).toBeInTheDocument()
    expect(screen.getByText('DIL-CRR-04117')).toBeInTheDocument()
    expect(screen.getByText(/not shown to external bodies/i)).toBeInTheDocument()
  })

  it('needs written reasons for anything but a favourable opinion, then sends it', async () => {
    const calls = mockApi({
      'GET /body/consultations': [open],
      'POST /body/consultations/c1/opinion': { ...open, result: 'UNFAVOURABLE', answeredOn: '2026-11-10' },
    })
    renderPage(<BodyPage />)
    const send = await screen.findByRole('button', { name: 'Send opinion' })
    expect(send).toBeEnabled() // favourable: no reasons needed

    await userEvent.selectOptions(screen.getByLabelText('Give your opinion'), 'UNFAVOURABLE')
    expect(send).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Reasons (required)'), 'Fire access too narrow')
    expect(send).toBeEnabled()

    await userEvent.click(send)
    const post = calls.find((c) => c.key === 'POST /body/consultations/c1/opinion')
    expect(post?.body).toEqual({ result: 'UNFAVOURABLE', note: 'Fire access too narrow' })
  })

  it('says so when no request is addressed to the body', async () => {
    mockApi({ 'GET /body/consultations': [] })
    renderPage(<BodyPage />)
    expect(await screen.findByText('There are no requests for your body.')).toBeInTheDocument()
  })
})
