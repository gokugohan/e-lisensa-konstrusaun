import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import i18n from '@/lib/i18n'
import { Markdown } from '@/lib/markdown'
import { HelpPage } from './help-page'

afterEach(() => vi.unstubAllGlobals())

function at(path: string) {
  void i18n.changeLanguage('en')
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>
        <Routes><Route path="/help" element={<HelpPage />} /><Route path="/help/:role" element={<HelpPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function serve(routes: Record<string, string>, me?: object) {
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
    if (url === '/api/me') return me ? new Response(JSON.stringify(me), { status: 200 }) : new Response(null, { status: 204 })
    if (url in routes) return new Response(routes[url], { status: 200 })
    return new Response('', { status: 404 })
  }))
}

describe('Help (role manuals)', () => {
  it('lists every role, with the signed-in user’s own manual first', async () => {
    serve({}, { displayName: 'Tina', roles: ['mop-technician'] })
    at('/help')
    const links = () => screen.getAllByRole('link').filter((l) => l.getAttribute('href')?.startsWith('/help/'))
    await vi.waitFor(() => expect(links()[0]).toHaveAttribute('href', '/help/technician')) // once the session is known
    expect(links()).toHaveLength(8) // seven roles + the public
    const first = links()[0]
    expect(first).toHaveTextContent('MOP technician and inspector')
    expect(first).toHaveTextContent('Your manual')
  })

  it('shows a manual with its draft notice and a PDF download', async () => {
    serve({ '/api/public/help/applicant': '# Applicant\n\n## 1. Start\n\nChoose **Log in**.\n\n![The form](img/01-apply-form.png)' })
    at('/help/applicant')
    expect(await screen.findByRole('heading', { name: 'Applicant' })).toBeInTheDocument()
    expect(screen.getByText(/Draft: these manuals are in English only/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Download PDF' })).toHaveAttribute('href', '/api/public/help/applicant.pdf')
    expect(screen.getByRole('img', { name: 'The form' })).toHaveAttribute('src', '/api/public/help/img/01-apply-form.png')
  })
})

describe('Markdown renderer', () => {
  it('renders text, never markup, and neutralises unsafe links', () => {
    render(<Markdown source={'Hello <img src=x onerror=alert(1)> [x](javascript:alert(1)) [ok](/verify)'} />)
    expect(document.querySelector('img')).toBeNull()
    expect(screen.getByText(/<img src=x/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'x' })).toHaveAttribute('href', '#')
    expect(screen.getByRole('link', { name: 'ok' })).toHaveAttribute('href', '/verify')
  })
})
