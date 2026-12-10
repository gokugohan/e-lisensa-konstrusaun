import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactElement } from 'react'
import { MemoryRouter } from 'react-router'
import i18n from '@/lib/i18n'

export function renderPage(ui: ReactElement, { lang = 'en', path = '/' } = {}) {
  void i18n.changeLanguage(lang)
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

/** Replaces fetch with a handler keyed by "METHOD /path". Returns the recorded calls. */
export function mockApi(routes: Record<string, unknown>) {
  const calls: { key: string; body?: unknown }[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url.replace(/^\/api/, '')}`
    // JSON bodies are parsed; a multipart body (FormData) is recorded as it is
    calls.push({ key, body: init?.body instanceof FormData ? init.body : init?.body ? JSON.parse(String(init.body)) : undefined })
    if (!(key in routes)) return new Response(JSON.stringify({ detail: 'err.generic' }), { status: 500 })
    return new Response(JSON.stringify(routes[key]), { status: 200, headers: { 'Content-Type': 'application/json' } })
  }))
  return calls
}
