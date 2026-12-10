// e-Lisensa service worker (ADR 0022): keeps the app itself (pages, scripts, fonts) so it opens without signal.
// It NEVER stores API answers, logins or documents: those can hold personal data (rule 6). The inspector's
// waiting visits live in IndexedDB (src/lib/outbox.ts), not here.
const CACHE = 'elisensa-shell-v1'

self.addEventListener('install', () => self.skipWaiting())
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', (event) => {
  const req = event.request
  const url = new URL(req.url)
  if (req.method !== 'GET' || url.origin !== self.location.origin) return
  if (/^\/(api|oauth2|login|logout)(\/|$)/.test(url.pathname)) return // never cached

  // A page: the network first (new releases), the saved page when offline.
  if (req.mode === 'navigate') {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res.ok) { const copy = res.clone(); caches.open(CACHE).then((c) => c.put('/', copy)) }
          return res
        })
        .catch(() => caches.match('/').then((r) => r || Response.error())),
    )
    return
  }
  // Built files have a hash in their name: saved forever; everything else static: refreshed in the background.
  if (/^\/(assets\/|icon-|favicon|manifest)/.test(url.pathname)) {
    event.respondWith(
      caches.match(req).then((hit) => hit || fetch(req).then((res) => {
        if (res.ok) { const copy = res.clone(); caches.open(CACHE).then((c) => c.put(req, copy)) }
        return res
      })),
    )
  }
})
