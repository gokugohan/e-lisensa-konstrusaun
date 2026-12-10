import { screen } from '@testing-library/react'
import { mockApi, renderPage } from '@/test/render'
import { LandingPage } from './landing-page'

afterEach(() => vi.unstubAllGlobals())

describe('Public landing page (ADR 0029)', () => {
  it.each(['tet', 'pt', 'en'])('renders in %s with no raw keys', async (lang) => {
    mockApi({})
    const { container } = renderPage(<LandingPage />, { lang })
    await screen.findAllByRole('heading', { level: 2 })
    expect(container.textContent).not.toMatch(/(?<![\w.])(landing|home|case|nav|app)\.[A-Za-z_.]{2,}/)
  })

  it('a visitor can check, log in, verify a licence and find help; the sample licence is marked SPECIMEN', async () => {
    mockApi({})
    renderPage(<LandingPage />)
    expect(await screen.findByRole('heading', { level: 1, name: 'Apply for a construction licence online' })).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: /Check if I need a licence/ })[0]).toHaveAttribute('href', '/check')
    expect(screen.getByRole('button', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: /Verify/ })[0]).toHaveAttribute('href', '/verify')
    expect(screen.getByText('Specimen')).toBeInTheDocument()
  })
})
