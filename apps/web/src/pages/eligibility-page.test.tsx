import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi, renderPage } from '@/test/render'
import { EligibilityPage } from './eligibility-page'

afterEach(() => vi.unstubAllGlobals())

describe('EligibilityPage', () => {
  it('sends the answers and shows the simplified outcome with a link to apply', async () => {
    const calls = mockApi({
      'POST /eligibility': {
        outcome: 'SIMPLIFIED', reasonKey: 'why.simplified',
        checks: [{ key: 'chk.cost', ok: true }, { key: 'chk.floors', ok: true }],
      },
    })
    renderPage(<EligibilityPage />)
    await userEvent.click(screen.getByRole('button', { name: 'See result' }))

    expect(await screen.findByText('Simplified regime')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Start an application/ })).toHaveAttribute('href', '/apply')
    expect(calls[0].body).toMatchObject({ workType: 'new', floors: 1, areaM2: 80, costUsd: 15000, urban: true })
  })

  it('does not offer to apply when building is not allowed', async () => {
    mockApi({ 'POST /eligibility': { outcome: 'NOT_ALLOWED', reasonKey: 'why.riskZone', checks: [] } })
    renderPage(<EligibilityPage />)
    await userEvent.click(screen.getByRole('switch', { name: /disaster-risk zone/ }))
    await userEvent.click(screen.getByRole('button', { name: 'See result' }))
    expect(await screen.findByText('Building not allowed')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Start an application/ })).toBeNull()
  })

  it('blocks a negative cost with a translated message', async () => {
    const calls = mockApi({})
    renderPage(<EligibilityPage />, { lang: 'pt' })
    const cost = screen.getByLabelText('Custo estimado (US$)')
    await userEvent.clear(cost)
    await userEvent.type(cost, '-5')
    await userEvent.click(screen.getByRole('button', { name: 'Ver resultado' }))
    await waitFor(() => expect(screen.getByText('Não pode ser negativo')).toBeInTheDocument())
    expect(calls).toHaveLength(0)
  })
})
