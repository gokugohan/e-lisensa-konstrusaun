// Screenshots of the running site for the README and the link preview (docs/images/, public/og-image.png).
// Usage: SITE=https://elisensa.apps.g-kakaroto.com DEMO_PASSWORD=... node scripts/readme-shots.mjs
// Logs in as demo users only; no real personal data on screen. Pages in Tetum (rule 3: Tetum first).
import { chromium } from '@playwright/test'
import { mkdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const site = (process.env.SITE ?? 'http://localhost:5173').replace(/\/+$/, '')
const images = fileURLToPath(new URL('../../../docs/images/', import.meta.url))
const ogImage = fileURLToPath(new URL('../public/og-image.png', import.meta.url))
mkdirSync(images, { recursive: true })

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL ?? 'msedge' }) // Edge ships with Windows, as in the e2e tests

async function open(viewport) {
  const context = await browser.newContext({ viewport })
  context.setDefaultTimeout(180_000)
  context.setDefaultNavigationTimeout(180_000)
  // The first-visit notice is already seen (notice-bar.tsx) and the language is Tetum (lib/i18n.ts).
  await context.addInitScript(() => {
    localStorage.setItem('elisensa.notice', '1')
    localStorage.setItem('elisensa.lang', 'tet')
  })
  return context.newPage()
}

async function settle(p) {
  await p.waitForLoadState('networkidle', { timeout: 180_000 }).catch(() => undefined)
  await p.waitForTimeout(1500)
}

function onSite(p) {
  if (!p.url().startsWith(site)) throw new Error(`left the site: ${p.url()}`)
}

// 1. Link preview (1280x640, the size GitHub and social sites expect) and the README hero: the public landing page.
{
  const p = await open({ width: 1280, height: 640 })
  await p.goto(site + '/')
  await settle(p)
  onSite(p)
  await p.screenshot({ path: ogImage })
  await p.screenshot({ path: images + 'social-preview.png' })
  await p.setViewportSize({ width: 1440, height: 900 })
  await settle(p)
  await p.screenshot({ path: images + 'landing.png' })
  await p.context().close()
}

// 2. Logged-in screens.
async function loggedIn(username, name) {
  const p = await open({ width: 1440, height: 900 })
  await p.goto(site + '/oauth2/authorization/keycloak')
  await p.fill('#username', username)
  await p.fill('#password', process.env.DEMO_PASSWORD)
  await p.click('#kc-login')
  await p.waitForURL((u) => u.href.startsWith(site) && !u.pathname.startsWith('/login'))
  await settle(p)
  onSite(p)
  await p.screenshot({ path: images + name })
  await p.context().close()
}

await loggedIn('tina.technician', 'technician-overview.png')
await loggedIn('ana.applicant', 'applicant-start.png')

await browser.close()
console.log('screenshots in docs/images/ and public/og-image.png')
