import { useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError, type VisitRequest } from '@/lib/api'

/**
 * The inspector's outbox (ADR 0022): a visit that could not be sent (no signal) is kept on the phone, with its photos,
 * and sent when the network is back. Safe to repeat: the phone's ids make the server store each visit and photo once
 * (PUT, ADR 0021). Only reference numbers, checklist answers, notes and photos are kept: no names (rule 6).
 */
export type QueuedPhoto = { id: string; file: File; latitude?: number; longitude?: number }
export type QueuedVisit = { id: string; request: VisitRequest; photos: QueuedPhoto[]; queuedAt: string; error?: string }

export interface OutboxStore {
  all(): Promise<QueuedVisit[]>
  put(v: QueuedVisit): Promise<void>
  remove(id: string): Promise<void>
  clear(): Promise<void>
}

/** IndexedDB keeps the photos (blobs) across restarts of the browser; localStorage cannot. */
function indexedDbStore(): OutboxStore {
  const open = () => new Promise<IDBDatabase>((resolve, reject) => {
    const r = indexedDB.open('elisensa-outbox', 1)
    r.onupgradeneeded = () => r.result.createObjectStore('visits', { keyPath: 'id' })
    r.onsuccess = () => resolve(r.result)
    r.onerror = () => reject(r.error)
  })
  const run = async <T>(mode: IDBTransactionMode, f: (s: IDBObjectStore) => IDBRequest<T>) => {
    const db = await open()
    try {
      return await new Promise<T>((resolve, reject) => {
        const req = f(db.transaction('visits', mode).objectStore('visits'))
        req.onsuccess = () => resolve(req.result)
        req.onerror = () => reject(req.error)
      })
    } finally { db.close() }
  }
  return {
    all: async () => (await run('readonly', (s) => s.getAll() as IDBRequest<QueuedVisit[]>)).sort((a, b) => a.queuedAt.localeCompare(b.queuedAt)),
    put: async (v) => { await run('readwrite', (s) => s.put(v)) },
    remove: async (id) => { await run('readwrite', (s) => s.delete(id)) },
    clear: async () => { await run('readwrite', (s) => s.clear()) },
  }
}

let store: OutboxStore | undefined
/** Tests replace the store; the app uses IndexedDB. */
export function setOutboxStore(s: OutboxStore | undefined) { store = s }
const current = () => (store ??= indexedDbStore())

const CHANGED = 'elisensa:outbox'
const changed = () => window.dispatchEvent(new Event(CHANGED))

export async function queueVisit(v: QueuedVisit) {
  await current().put(v)
  changed()
}
export const pendingVisits = () => current().all()
export async function discardVisit(id: string) {
  await current().remove(id)
  changed()
}
export async function clearOutbox() {
  await current().clear()
  changed()
}

export type FlushResult = { sent: number; waiting: number; failed: number }
let flushing: Promise<FlushResult> | undefined

/** Sends what is queued, oldest first. Stops at the first sign that the network or the session is gone. */
export function flushOutbox(): Promise<FlushResult> {
  return (flushing ??= doFlush().finally(() => { flushing = undefined; changed() }))
}

async function doFlush(): Promise<FlushResult> {
  const s = current()
  let sent = 0
  let failed = 0
  const all = (await s.all()).filter((q) => !q.error) // refused ones wait for the user (discard), never retried blindly
  for (const q of all) {
    try {
      await api.saveVisit(q.id, q.request)
      let left = q.photos
      for (const p of q.photos) {
        await api.saveVisitPhoto(q.id, p.id, p.file, p.latitude != null && p.longitude != null ? { latitude: p.latitude, longitude: p.longitude } : undefined)
        left = left.filter((x) => x.id !== p.id)
        await s.put({ ...q, photos: left, error: undefined }) // progress survives a second loss of signal
      }
      await s.remove(q.id)
      sent++
    } catch (e) {
      if (!(e instanceof ApiError) || e.status === 0 || e.status === 401 || e.status >= 500) break // later; keep everything
      await s.put({ ...q, error: e.key }) // the server refused it (e.g. the case is gone): shown, never retried blindly
      failed++
    }
  }
  const waiting = (await s.all()).filter((q) => !q.error).length
  return { sent, waiting, failed }
}

/** The queue, kept current; sends automatically when the phone is back online. */
/** `auto`: also retry every few seconds while something waits ('online' often fires before the connection really works). */
export function useOutbox(onSent?: (n: number) => void, auto = false) {
  const [items, setItems] = useState<QueuedVisit[]>([])
  const refresh = useCallback(() => { void pendingVisits().then(setItems).catch(() => setItems([])) }, [])
  const sent = useRef(onSent) // a ref keeps the listeners and the timer from being re-created on every render
  sent.current = onSent
  const send = useCallback(async () => {
    const r = await flushOutbox().catch(() => undefined)
    if (r && r.sent > 0) sent.current?.(r.sent)
    return r
  }, [])
  useEffect(() => {
    refresh()
    window.addEventListener(CHANGED, refresh)
    const online = () => { void send() }
    window.addEventListener('online', online)
    if (navigator.onLine) void send()
    const timer = auto ? window.setInterval(() => { if (navigator.onLine) void send() }, 8_000) : undefined
    return () => {
      window.removeEventListener(CHANGED, refresh); window.removeEventListener('online', online)
      if (timer) window.clearInterval(timer)
    }
  }, [refresh, send, auto])
  return { items, send }
}
