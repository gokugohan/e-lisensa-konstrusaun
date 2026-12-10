import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import i18n from '@/lib/i18n'
import { mockApi } from '@/test/render'
import { setOutboxStore, type QueuedVisit } from '@/lib/outbox'
import { InspectorAgendaPage, SiteVisitsPanel, VisitPage } from './inspector-pages'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))
vi.setConfig({ testTimeout: 15_000 })

const ids = ['v-1', 'p-1', 'p-2']
beforeEach(() => {
  let n = 0
  vi.spyOn(crypto, 'randomUUID').mockImplementation(() => ids[n++ % ids.length] as `${string}-${string}-${string}-${string}-${string}`)
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => {} }))
})
afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); toast.error.mockReset(); toast.success.mockReset() })

function at(path: string, el: React.ReactElement, route = '*') {
  void i18n.changeLanguage('en')
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={route} element={el} />
          <Route path="/officer/applications/:id" element={<p>case page</p>} />
          <Route path="/enforcement/:id" element={<p>enforcement page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const me = { subject: 's', displayName: 'Tina', roles: ['mop-technician'] }
const agenda = [
  { kind: 'INSPECTION', applicationId: 'a1', reference: 'LC-2026-0001', parcelCadastralId: 'DIL-DAL-00001', what: 'new', date: '2026-12-10' },
  { kind: 'ENFORCEMENT', enforcementCaseId: 'e1', reference: 'EMB-2026-0001', parcelCadastralId: 'DIL-DAL-00002', what: 'NO_LICENCE', date: '2026-11-19' },
]
const checklist = ['asApproved', 'siteNotice']
const savedVisit = (over: object = {}) => ({
  id: 'v-1', applicationId: 'a1', parcelCadastralId: 'DIL-DAL-00001', visitedAt: '2026-11-20T01:00:00Z',
  receivedAt: '2026-11-20T01:00:01Z', checklist: {}, mine: true, photos: [], ...over,
})

describe('Inspector agenda (DL 9/2022 arts. 37-39; Law 1/2025 art. 4)', () => {
  it('lists inspections and stop orders without names, each with a visit link', async () => {
    mockApi({ 'GET /me': me, 'GET /inspector/agenda': agenda })
    at('/inspector', <InspectorAgendaPage />)
    expect(await screen.findByText('LC-2026-0001')).toBeInTheDocument()
    expect(screen.getByText('Final inspection')).toBeInTheDocument()
    expect(screen.getByText('Stop order')).toBeInTheDocument()
    expect(screen.getByText(/DIL-DAL-00001 · New building · set for 10 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/DIL-DAL-00002 · Works without a licence/)).toBeInTheDocument()
    const links = screen.getAllByRole('link', { name: 'Record a visit' }).map((a) => a.getAttribute('href'))
    expect(links).toEqual(['/inspector/visit?application=a1', '/inspector/visit?case=e1'])
  })
})

describe('Site-visit report', () => {
  it('art37_visitSendsChecklistAndNotes_thenOpensTheCase', async () => {
    const calls = mockApi({ 'GET /me': me, 'GET /inspector/agenda': agenda, 'GET /inspector/checklist': checklist,
      'PUT /inspector/visits/v-1': savedVisit() })
    at('/inspector/visit?application=a1', <VisitPage />)
    expect(await screen.findByText(/LC-2026-0001 · DIL-DAL-00001/)).toBeInTheDocument()
    await userEvent.click(within('Works as approved', 'OK'))
    await userEvent.click(within('Site notice displayed', 'Not OK'))
    await userEvent.type(screen.getByLabelText('Notes'), 'Notice missing')
    await userEvent.click(screen.getByRole('button', { name: 'Save visit' }))
    expect(await screen.findByText('case page')).toBeInTheDocument()
    const put = calls.find((c) => c.key === 'PUT /inspector/visits/v-1')!.body as Record<string, unknown>
    expect(put).toMatchObject({ applicationId: 'a1', checklist: { asApproved: 'OK', siteNotice: 'NOT_OK' }, notes: 'Notice missing' })
    expect(put.stopOrder).toBeUndefined()
  })

  it('law1_2025_art4_stopOrderNeedsPlaceAndDescription_andOpensACase', async () => {
    const calls = mockApi({ 'GET /me': me, 'GET /inspector/agenda': [], 'GET /inspector/checklist': checklist,
      'PUT /inspector/visits/v-1': savedVisit({ applicationId: undefined, enforcementCaseId: 'e9', enforcementReference: 'EMB-2026-0009' }) })
    at('/inspector/visit', <VisitPage />)
    await userEvent.type(await screen.findByLabelText('Cadastral number'), 'dil-dal-01234')
    await userEvent.click(screen.getByRole('checkbox', { name: /Order the works to stop/ }))
    const save = screen.getByRole('button', { name: 'Save visit' })
    expect(save).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Location'), 'Bairro Pite')
    await userEvent.type(screen.getByLabelText('Description (no names)'), 'Two storeys, no licence')
    await userEvent.click(save)
    expect(await screen.findByText('enforcement page')).toBeInTheDocument()
    expect(calls.find((c) => c.key === 'PUT /inspector/visits/v-1')!.body).toMatchObject({
      parcelCadastralId: 'DIL-DAL-01234', stopOrder: { location: 'Bairro Pite', finding: 'NO_LICENCE', description: 'Two storeys, no licence' } })
    expect(toast.success).toHaveBeenCalledWith('Visit saved. Stop order EMB-2026-0009 opened.')
  })

  it('a lost photo upload is sent again with the same ids, the visit is not sent twice', async () => {
    let photoTries = 0
    const calls: string[] = []
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
      const key = `${init?.method ?? 'GET'} ${url.replace(/^\/api/, '')}`
      calls.push(key)
      const ok = (b: unknown) => new Response(JSON.stringify(b), { status: 200, headers: { 'Content-Type': 'application/json' } })
      if (key === 'GET /inspector/agenda') return ok(agenda)
      if (key === 'GET /inspector/checklist') return ok(checklist)
      if (key === 'PUT /inspector/visits/v-1') return ok(savedVisit())
      if (key === 'PUT /inspector/visits/v-1/photos/p-1') {
        if (photoTries++ === 0) throw new TypeError('offline')
        return ok({ id: 'p-1', takenAt: '2026-11-20T01:00:00Z' })
      }
      return ok(me)
    }))
    at('/inspector/visit?application=a1', <VisitPage />)
    await screen.findByText(/LC-2026-0001/)
    const input = document.querySelector('input[type=file]') as HTMLInputElement
    await userEvent.upload(input, new File([new Uint8Array([0xff, 0xd8, 0xff])], 'site.jpg', { type: 'image/jpeg' }))
    expect(screen.getByAltText('Photo 1')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Save visit' }))
    expect(await screen.findByRole('button', { name: 'Send again' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Send again' }))
    expect(await screen.findByText('case page')).toBeInTheDocument()
    expect(calls.filter((k) => k === 'PUT /inspector/visits/v-1')).toHaveLength(1)
    expect(calls.filter((k) => k === 'PUT /inspector/visits/v-1/photos/p-1')).toHaveLength(2)
  })
})

describe('Site visits on a case (staff only, rule 6)', () => {
  it('shows the results, the location and the photos', async () => {
    mockApi({ 'GET /me': me, 'GET /inspector/visits?applicationId=a1': [savedVisit({
      latitude: -8.556, longitude: 125.578, accuracyM: 12, checklist: { asApproved: 'NOT_OK' }, notes: 'Extra floor',
      photos: [{ id: 'p-1', takenAt: '2026-11-20T01:00:00Z' }] })] })
    at('/', <SiteVisitsPanel applicationId="a1" />)
    expect(await screen.findByText('Works as approved: Not OK')).toBeInTheDocument()
    expect(screen.getByText(/-8.55600, 125.57800/)).toBeInTheDocument()
    expect(screen.getByText('Extra floor')).toBeInTheDocument()
    expect(screen.getByAltText('Photo 1')).toHaveAttribute('src', '/api/inspector/photos/p-1')
    await waitFor(() => expect(screen.getByRole('link', { name: 'Record a visit' })).toHaveAttribute('href', '/inspector/visit?application=a1'))
  })
})

/** The result button of one checklist item. */
function within(item: string, result: string) {
  const group = screen.getByRole('group', { name: item })
  return Array.from(group.querySelectorAll('label')).find((l) => l.textContent === result)!
}

describe('Offline (ADR 0022)', () => {
  it('no signal: the visit goes to the phone queue, the agenda lists it', async () => {
    const stored = new Map<string, QueuedVisit>()
    setOutboxStore({
      all: async () => [...stored.values()],
      put: async (v) => { stored.set(v.id, v) },
      remove: async (id) => { stored.delete(id) },
      clear: async () => { stored.clear() },
    })
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
      const key = `${init?.method ?? 'GET'} ${String(url).replace(/^\/api/, '')}`
      if (key === 'GET /inspector/agenda') return new Response(JSON.stringify(agenda), { status: 200 })
      if (key === 'GET /inspector/checklist') return new Response(JSON.stringify(checklist), { status: 200 })
      if (key.startsWith('GET /me')) return new Response(JSON.stringify(me), { status: 200 })
      throw new TypeError('offline')
    }))
    at('/inspector/visit?application=a1', <VisitPage />)
    await screen.findByText(/LC-2026-0001/)
    await userEvent.click(within('Works as approved', 'Not OK'))
    await userEvent.upload(document.querySelector('input[type=file]') as HTMLInputElement, new File([new Uint8Array([1])], 's.jpg', { type: 'image/jpeg' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save visit' }))
    await waitFor(() => expect(toast.success).toHaveBeenCalledWith(expect.stringContaining('kept on this phone')))
    expect([...stored.values()]).toMatchObject([{ id: 'v-1', request: { applicationId: 'a1', checklist: { asApproved: 'NOT_OK' } }, photos: [{ id: 'p-1' }] }])
    setOutboxStore(undefined)
  })
})
