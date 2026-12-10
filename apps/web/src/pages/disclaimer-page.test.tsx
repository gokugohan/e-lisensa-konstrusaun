import { screen } from '@testing-library/react'
import { mockApi, renderPage } from '@/test/render'
import { DisclaimerPage } from './disclaimer-page'

afterEach(() => vi.unstubAllGlobals())

describe('Disclaimer (ADR 0032)', () => {
  it.each(['tet', 'pt', 'en'])('every section exists in %s', async (lang) => {
    mockApi({})
    const { container } = renderPage(<DisclaimerPage />, { lang })
    expect(await screen.findAllByRole('heading', { level: 2 })).toHaveLength(7)
    expect(container.textContent).not.toMatch(/(?<![\w.])disc\.[A-Za-z_.]{2,}/)
  })

  it('says the check is informative, the law prevails and documents are SPECIMEN', async () => {
    mockApi({})
    renderPage(<DisclaimerPage />)
    expect(await screen.findByText(/does not replace MOP's examination/)).toBeInTheDocument()
    expect(screen.getByText(/Where this site and the law differ, the law prevails/)).toBeInTheDocument()
    expect(screen.getByText(/marked SPECIMEN and have no legal value/)).toBeInTheDocument()
  })
})
