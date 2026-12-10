import { flushOutbox, queueVisit, setOutboxStore, type OutboxStore, type QueuedVisit } from './outbox'

/** In-memory stand-in for IndexedDB (jsdom has none); the real store is exercised by the browser test. */
function memory(): OutboxStore & { rows: Map<string, QueuedVisit> } {
  const rows = new Map<string, QueuedVisit>()
  return {
    rows,
    all: async () => [...rows.values()].sort((a, b) => a.queuedAt.localeCompare(b.queuedAt)),
    put: async (v) => { rows.set(v.id, v) },
    remove: async (id) => { rows.delete(id) },
    clear: async () => { rows.clear() },
  }
}

const visit = (id: string, at: string, photos: string[] = []): QueuedVisit => ({
  id, queuedAt: at,
  request: { applicationId: 'a1', visitedAt: '2026-11-20T01:00:00Z', checklist: { asApproved: 'OK' } },
  photos: photos.map((p) => ({ id: p, file: new File([new Uint8Array([1])], `${p}.jpg`, { type: 'image/jpeg' }), latitude: -8.55, longitude: 125.57 })),
})

type Handler = (key: string) => Response | Promise<Response> | undefined
function fakeServer(handler: Handler) {
  const calls: string[] = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url.replace(/^\/api/, '')}`
    calls.push(key)
    const r = await handler(key)
    if (r === 'offline' as unknown) throw new TypeError('offline')
    return r ?? new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } })
  }))
  return calls
}
const refuse = (detail: string, status = 400) => new Response(JSON.stringify({ detail }), { status })

let store: ReturnType<typeof memory>
beforeEach(() => { store = memory(); setOutboxStore(store) })
afterEach(() => { vi.unstubAllGlobals(); setOutboxStore(undefined) })

describe('inspector outbox (ADR 0022)', () => {
  it('sends the visit and then its photos, oldest first, and empties the queue', async () => {
    const calls = fakeServer(() => undefined)
    await queueVisit(visit('v2', '2026-11-20T02:00:00Z'))
    await queueVisit(visit('v1', '2026-11-20T01:00:00Z', ['p1', 'p2']))
    expect(await flushOutbox()).toEqual({ sent: 2, waiting: 0, failed: 0 })
    expect(calls).toEqual(['PUT /inspector/visits/v1', 'PUT /inspector/visits/v1/photos/p1', 'PUT /inspector/visits/v1/photos/p2', 'PUT /inspector/visits/v2'])
    expect(store.rows.size).toBe(0)
  })

  it('no network: nothing is lost, everything waits', async () => {
    fakeServer(() => 'offline' as unknown as Response)
    await queueVisit(visit('v1', '2026-11-20T01:00:00Z', ['p1']))
    expect(await flushOutbox()).toEqual({ sent: 0, waiting: 1, failed: 0 })
    expect(store.rows.get('v1')?.photos).toHaveLength(1)
    expect(store.rows.get('v1')?.error).toBeUndefined()
  })

  it('a second loss of signal keeps only the photos still to send, and the visit is not sent as new', async () => {
    let photoCalls = 0
    const calls = fakeServer((key) => (key.includes('/photos/') && ++photoCalls === 2 ? ('offline' as unknown as Response) : undefined))
    await queueVisit(visit('v1', '2026-11-20T01:00:00Z', ['p1', 'p2']))
    expect(await flushOutbox()).toMatchObject({ sent: 0, waiting: 1 })
    expect(store.rows.get('v1')?.photos.map((p) => p.id)).toEqual(['p2'])
    expect(await flushOutbox()).toMatchObject({ sent: 1, waiting: 0 })
    // the visit is sent again with the same id on purpose: the server stores it once (idempotent PUT)
    expect(calls.filter((k) => k === 'PUT /inspector/visits/v1')).toHaveLength(2)
    expect(calls.filter((k) => k.endsWith('/photos/p1'))).toHaveLength(1)
  })

  it('a visit the server refuses is kept with its reason, not retried, and does not block the next one', async () => {
    const calls = fakeServer((key) => (key === 'PUT /inspector/visits/v1' ? refuse('err.applicationNotFound') : undefined))
    await queueVisit(visit('v1', '2026-11-20T01:00:00Z'))
    await queueVisit(visit('v2', '2026-11-20T02:00:00Z'))
    expect(await flushOutbox()).toEqual({ sent: 1, waiting: 0, failed: 1 })
    expect(store.rows.get('v1')?.error).toBe('err.applicationNotFound')
    await flushOutbox()
    expect(calls.filter((k) => k === 'PUT /inspector/visits/v1')).toHaveLength(1) // not tried again
  })

  it('a signed-out session keeps everything (401) and stops', async () => {
    const calls = fakeServer(() => refuse('err.notAuthenticated', 401))
    await queueVisit(visit('v1', '2026-11-20T01:00:00Z'))
    await queueVisit(visit('v2', '2026-11-20T02:00:00Z'))
    expect(await flushOutbox()).toMatchObject({ sent: 0, waiting: 2 })
    expect(calls).toHaveLength(1)
  })
})
