import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ApplicationView } from '@/lib/api'
import { renderPage } from '@/test/render'
import { DocumentsPanel } from './documents-panel'

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn() }))
vi.mock('sonner', () => ({ toast }))

afterEach(() => {
  vi.unstubAllGlobals()
  toast.error.mockReset()
})

const a = { id: 'a1', status: 'DRAFT', timeline: [] } as unknown as ApplicationView
const doc = { id: 'd1', kind: 'cadastralPlan', stage: 1, fileName: 'Planta.pdf', contentType: 'application/pdf', sizeBytes: 2048, sha256: 'x', uploadedOn: '2026-11-19T02:00:00Z' }
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

/** fetch stub that also records multipart uploads (FormData bodies). */
function stubFetch(uploadAnswer: Response) {
  const uploads: FormData[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    if (url === '/api/applications/a1/documents' && init?.method === 'POST') {
      uploads.push(init.body as FormData)
      return uploadAnswer
    }
    if (url === '/api/applications/a1/documents') return json([doc])
    if (url === '/api/document-kinds') return json([{ kind: 'cadastralPlan', stage: 1 }, { kind: 'idCard', stage: 1 }, { kind: 'architecture', stage: 2 }])
    return json({ detail: 'err.generic' }, 500)
  }))
  return uploads
}

describe('DocumentsPanel (arts. 10(2), 17)', () => {
  it('lists documents with a download link and offers only the open stage’s types', async () => {
    stubFetch(json(doc))
    renderPage(<DocumentsPanel a={a} canUpload />)
    expect(await screen.findByText('Planta.pdf', { exact: false })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Download' })).toHaveAttribute('href', '/api/applications/a1/documents/d1/content')
    const select = await screen.findByLabelText('Document type')
    const options = Array.from((select as HTMLSelectElement).options).map((o) => o.value)
    expect(options).toEqual(['cadastralPlan', 'idCard']) // stage 2 (architecture) is not open yet
  })

  it('sends the file with its type and shows the server’s virus refusal in plain words', async () => {
    const uploads = stubFetch(json({ detail: 'err.fileInfected' }, 400))
    renderPage(<DocumentsPanel a={a} canUpload />)
    await userEvent.selectOptions(await screen.findByLabelText('Document type'), 'idCard')
    await userEvent.upload(screen.getByLabelText('File'), new File(['%PDF-1.4'], 'bi.pdf', { type: 'application/pdf' }))
    await vi.waitFor(() => expect(toast.error).toHaveBeenCalledWith(expect.stringMatching(/contains a virus and was not accepted/)))
    expect(uploads[0].get('kind')).toBe('idCard')
    expect((uploads[0].get('file') as File).name).toBe('bi.pdf')
  })

  it('staff see the documents but get no upload form', async () => {
    stubFetch(json(doc))
    renderPage(<DocumentsPanel a={a} canUpload={false} />)
    expect(await screen.findByText('Planta.pdf', { exact: false })).toBeInTheDocument()
    expect(screen.queryByLabelText('File')).toBeNull()
  })
})

describe('DocumentsPanel: removing a wrong upload (art. 10(2))', () => {
  it('offers to remove an upload of the open stage, and sends the removal', async () => {
    const calls: string[] = []
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
      calls.push(`${init?.method ?? 'GET'} ${url}`)
      if (url === '/api/applications/a1/documents/d1' && init?.method === 'DELETE') return new Response(null, { status: 204 })
      if (url === '/api/applications/a1/documents') return json([doc])
      if (url === '/api/document-kinds') return json([{ kind: 'cadastralPlan', stage: 1 }])
      if (url === '/api/applications/a1/checklist') return json([])
      return json({ detail: 'err.generic' }, 500)
    }))
    renderPage(<DocumentsPanel a={a} canUpload />)
    await userEvent.click(await screen.findByRole('button', { name: 'Remove Official cadastral plan' }))
    expect(calls).toContain('DELETE /api/applications/a1/documents/d1')
  })

  it('staff see no remove button', async () => {
    vi.stubGlobal('fetch', vi.fn(async (url: string) => (url === '/api/applications/a1/documents' ? json([doc]) : json([]))))
    renderPage(<DocumentsPanel a={a} canUpload={false} />)
    expect(await screen.findByText('Planta.pdf', { exact: false })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Remove/ })).toBeNull()
  })
})
