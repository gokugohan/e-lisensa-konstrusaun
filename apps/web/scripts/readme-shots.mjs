// Screenshots of the running site for the README and GitHub's social preview (docs/images/).
// Usage: SITE=https://elisensa.apps.g-kakaroto.com DEMO_PASSWORD=... node scripts/readme-shots.mjs
// Logs in as demo users only; no real personal data on screen.
import { chromium } from '@playwright/test'
import { mkdirSync } from 'node:fs'

const site = (process.env.SITE ?? 'http://localhost:5173').replace(/\/+$/, '')
const out = new URL('../../../docs/images/', import.meta.url)
mkdirSync(out, { recursive: true })
const file = (name) => new URL(name, out).pathname.replace(/^\/([A-Za-z]:)/, '$1')

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL ?? 'msedge' }) // Edge ships with Windows, as in the e2e tests

async function page(viewport, scale = 1) {
  const context = await browser.newContext({ viewport, deviceScaleFactor: scale, locale: 'en' })
  context.setDefaultTimeout(180_000)
  context.setDefaultNavigationTimeout(180_000)
  const p = await context.newPage()
  return p
}

async function dismissNotice(p) {
  const ok = p.getByRole('button', { name: /ok|understand|accept|di'ak|komprende/i }).first()
  if (await ok.isVisible().catch(() => false)) await ok.click()
}

async function settle(p) {
  await p.waitForLoadState('networkidle', { timeout: 180_000 }).catch(() => undefined)
  await p.waitForTimeout(800)
}

// 1. Social preview (GitHub recommends 1280x640) and README hero: the public landing page.
{
  const p = await page({ width: 1280, height: 640 })
  await p.goto(site + '/')
  await settle(p)
  await dismissNotice(p)
  await settle(p)
  await p.screenshot({ path: file('social-preview.png') })
  await p.screenshot({ path: file('../../apps/web/public/og-image.png') }) // link preview (index.html)
  await p.setViewportSize({ width: 1440, height: 900 })
  await settle(p)
  await p.screenshot({ path: file('landing.png') })
  await p.context().close()
}

// 2. Logged-in screens.
async function loggedIn(username, path, name) {
  const p = await page({ width: 1440, height: 900 })
  await p.goto(site + '/oauth2/authorization/keycloak')
  await p.fill('#username', username)
  await p.fill('#password', process.env.DEMO_PASSWORD)
  await p.click('#kc-login')
  await p.waitForURL((u) => u.href.startsWith(site) && !u.pathname.startsWith('/login'))
  await settle(p)
  if (path) { await p.goto(site + path); await settle(p) }
  await dismissNotice(p)
  await settle(p)
  await p.screenshot({ path: file(name) })
  await p.context().close()
}

await loggedIn('tina.technician', null, 'technician-overview.png')
await loggedIn('ana.applicant', null, 'applicant-start.png')

await browser.close()
console.log('screenshots in docs/images/')
