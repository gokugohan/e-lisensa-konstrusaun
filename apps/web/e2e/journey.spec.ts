import fs from 'node:fs'
import { expect, test, type Browser, type BrowserContext, type Page } from '@playwright/test'

/**
 * Smoke test of the whole licensing journey through the real screens, Sprints 1-5:
 * draft (art. 10) -> stage-1 documents (art. 10(2)) -> submit -> completeness (art. 13) -> preliminary decision
 * (art. 15) -> technical designs (art. 16) -> proposal and Director-General decision (art. 20) -> fees and payment
 * (arts. 24, 29) -> issue (art. 26) -> licence and site notice PDFs (arts. 26, 27) -> public check (initials only).
 * Each role logs in through Keycloak in its own browser context. Dev stack only; demo password `dev-only`.
 */

const SHOTS = 'test-results/journey'

async function session(browser: Browser, user?: string): Promise<{ ctx: BrowserContext; page: Page; errors: string[] }> {
  const ctx = await browser.newContext()
  // English UI for stable selectors; the language switch itself is covered by the unit tests.
  // English UI; the first-visit notice already seen (its own test below checks it)
  await ctx.addInitScript(() => { try { localStorage.setItem('elisensa.lang', 'en'); if (!sessionStorage.getItem('e2e.notice')) localStorage.setItem('elisensa.notice', '1') } catch { /* ignore */ } })
  const page = await ctx.newPage()
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  if (user) {
    await page.goto('/')
    await page.getByRole('button', { name: 'Log in', exact: true }).click()
    await page.locator('#username').fill(user)
    await page.locator('#password').fill('dev-only')
    await page.locator('#kc-login').click()
    await expect(page.getByRole('button', { name: 'Account' })).toBeVisible()
  }
  return { ctx, page, errors }
}

/** A tiny but real PDF (the server checks the bytes, size and runs ClamAV on every upload). */
const pdf = (name: string) => ({
  name: `${name}.pdf`,
  mimeType: 'application/pdf',
  buffer: Buffer.from(`%PDF-1.4\n% ${name}\n1 0 obj << /Type /Catalog >> endobj\n%%EOF\n`),
})

/** Uploads every required document of the open stage that is still missing, through the documents card. */
async function uploadMissing(page: Page) {
  const missing = page.locator('li', { hasText: 'Missing' })
  await expect(page.getByText('Required documents')).toBeVisible()
  for (let guard = 0; guard < 40 && (await missing.count()) > 0; guard++) {
    const label = (await missing.first().locator('span').first().textContent())!.trim()
    await page.locator('#doc-kind').selectOption({ label })
    const done = page.waitForResponse((r) => r.url().includes('/documents') && r.request().method() === 'POST')
    await page.locator('#doc-file').setInputFiles(pdf(label.replace(/\W+/g, '-')))
    expect((await done).status(), `upload of ${label}`).toBe(201)
    await expect(page.locator('li', { hasText: label }).filter({ hasText: 'Received' }).first()).toBeVisible()
  }
  await expect(missing).toHaveCount(0)
}

/** A small real PNG (the server re-encodes photos to drop their metadata, so the bytes must be a valid image). */
const png = (name: string) => ({
  name: `${name}.png`,
  mimeType: 'image/png',
  buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAABgAAAAYCAIAAABvFaqvAAADkklEQVR4nBWTkRZFIRRED8dxHMdxHMdxvDm+HMdxHMdx3He89c4HzDozs0dEUIIWjGAFJ3ghCFFIQhaKgFCFT2hCF4YwhSVs4QhXeIKIQim0wiiswim8IiiiIimyoihQVMWnaIquGIqpWIqtOIqreAoRjdJojdFYjdN4TdBETdJkTdGgqZpP0zRdMzRTszRbczRX8zQiBmXQBmOwBmfwhmCIhmTIhmLAUA2foRm6YRimYRm24Riu4RlELMqiLcZiLc7iLcESLcmSLcWCpVo+S7N0y7BMy7Jsy7Fcy7OIOJRDO4zDOpzDO4IjOpIjO4oDR3V8jubojuGYjuXYjuO4jucQ8SiP9hiP9TiP9wRP9CRP9hQPnur5PM3TPcMzPcuzPcdzPc8jElABHTABG3ABHwiBGEiBHCgBAjXwBVqgB0ZgBlZgB07gBl5AJKIiOmIiNuIiPhIiMZIiOVIiRGrki7RIj4zIjKzIjpzIjbyISEIldMIkbMIlfCIkYiIlcqIkSNTEl2iJnhiJmViJnTiJm3gJkYzK6IzJ2IzL+EzIxEzK5EzJkKmZL9MyPTMyM7MyO3MyN/MyIgVV0AVTsAVX8IVQiIVUyIVSoFALX6EVemEUZmEVduEUbuEVRP4DQP+hw/6Lxv/DJf4Nkf8i/6vwQYMOAyYs2HDgwgORiqroiqnYiqv4SqjESqrkSql/mVr5Kq3SK6MyK6uyK6dyK68i8qE+9If5sB/uw3+Ej/iRPvJH+f7P1I/vo330j/ExP9bH/jgf9+N9iDRUQzdMwzZcwzdCIzZSIzdK+1uqja/RGr0xGrOxGrtxGrfxGiId1dEd07Ed1/Gd0Imd1Mmd0v/B1M7XaZ3eGZ3ZWZ3dOZ3beR2RgRrogRnYgRv4QRjEQRrkQRn/eOvgG7RBH4zBHKzBHpzBHbyByERN9MRM7MRN/CRM4iRN8qTMf0l18k3apE/GZE7WZE/O5E7eRGShFnphFnbhFn4RFnGRFnlR1r/quvgWbdEXYzEXa7EXZ3EXbyGyURu9MRu7cRu/CZu4SZu8KfsPTN18m7bpm7GZm7XZm7O5m7cROaiDPpiDPbiDP4RDPKRDPpTzx64evkM79MM4zMM67MM53MM7iFzURV/MxV7cxV/CJV7SJV/K/cNbL9+lXfplXOZlXfblXO7lXUQe6qEf5mEf7uEf4REf6ZEf5f0nUB/foz36YzzmYz324zzu4z1+L0ETrrvtdzIAAAAASUVORK5CYII=', 'base64'),
})

const status = (page: Page, text: string) => expect(page.locator('h1 + span, h1 ~ *').filter({ hasText: text }).first()).toBeVisible()

test('whole journey to an issued licence, through the screens', async ({ browser }) => {
  const ana = await session(browser, 'ana.applicant')
  const tina = await session(browser, 'tina.technician')
  const dina = await session(browser, 'dina.director')
  // Every screen it photographs must be fully translated: no raw keys such as "kind.WORKS_PERIOD" (project rule 3).
  const shot = async (p: Page, n: string) => {
    expect(await p.locator('body').innerText(), n).not.toMatch(/(?<![\w.])(kind|status|ev|doc|docs|err|act|work|use|f|insp|works|ul|lapse)\.(?!pdf\b)[A-Za-z_]{3,}/m)
    await p.evaluate(() => window.scrollTo(0, 0)) // a sticky header is drawn mid-image otherwise
    await p.screenshot({ path: `${SHOTS}/${n}.png`, fullPage: true })
  }

  // --- Applicant: draft (art. 10) ----------------------------------------------------------------
  await ana.page.getByRole('navigation').getByRole('link', { name: 'New application' }).click()
  await ana.page.locator('#applicantName').fill('Ana Maria Ximenes')
  await ana.page.locator('#applicantIdNumber').fill('BI-9999 0100')
  await ana.page.locator('#parcelCadastralId').fill(`DIL-ETE-${String(Date.now() % 100000).padStart(5, '0')}`)
  await ana.page.locator('#workType').selectOption('extension')
  await ana.page.locator('#floors').fill('2')
  await ana.page.locator('#grossAreaM2').fill('150')
  await ana.page.locator('#costUsd').fill('40000')
  await ana.page.locator('#worksMonths').fill('18') // art. 25: the applicant states the works period
  await shot(ana.page, '01-apply-form')
  await ana.page.getByRole('button', { name: 'Save and add documents' }).click()
  await ana.page.waitForURL(/\/applications\/[0-9a-f-]{36}$/)
  const id = ana.page.url().split('/').pop()!
  const reference = (await ana.page.locator('h1').textContent())!.trim()

  // --- Stage-1 documents, then submit (art. 10(2), 13(2)) -----------------------------------------
  await expect(ana.page.getByRole('button', { name: 'Submit application' })).toBeDisabled()
  await uploadMissing(ana.page)
  await shot(ana.page, '02-draft-documents')
  await ana.page.getByRole('button', { name: 'Submit application' }).click()
  await status(ana.page, 'Being checked')

  // --- Technician: completeness (art. 13) and preliminary decision (art. 15) -----------------------
  await tina.page.getByRole('link', { name: 'Work queue' }).click() // from her overview (start page after login)
  await tina.page.reload() // the queue was loaded before this application existed
  await tina.page.getByRole('link', { name: reference }).click()
  await shot(tina.page, '03-officer-check')
  await tina.page.getByRole('button', { name: 'Complete', exact: true }).click()
  await tina.page.getByRole('button', { name: 'Approve preliminary design' }).click()
  await expect(tina.page.getByRole('button', { name: 'Approve preliminary design' })).toBeHidden()

  // --- Applicant: technical designs (art. 16) ---------------------------------------------------------
  await ana.page.reload()
  await uploadMissing(ana.page)
  await shot(ana.page, '04-technical-designs')
  await ana.page.getByRole('button', { name: 'Send technical designs' }).click()
  await expect(ana.page.getByRole('button', { name: 'Send technical designs' })).toBeHidden()

  // --- Technician proposes, Director-General decides (art. 20) ---------------------------------------
  await tina.page.reload()
  await tina.page.getByRole('button', { name: 'Propose approval' }).click()
  await expect(tina.page.getByRole('button', { name: 'Propose approval' })).toBeHidden()
  await dina.page.getByRole('link', { name: 'Decisions to sign' }).click() // her start page after login
  await dina.page.reload() // loaded before the proposal existed
  await dina.page.getByRole('link', { name: reference }).click()
  await dina.page.getByRole('textbox').fill('Keep a 3 m setback from the road.')
  await shot(dina.page, '05-director-decision')
  await dina.page.getByRole('button', { name: 'Approve licence' }).click()
  await expect(dina.page.getByRole('button', { name: 'Approve licence' })).toBeHidden()

  // --- Applicant: fee notice, receipt, declare payment (arts. 24, 29) ------------------------------------
  await ana.page.reload()
  await expect(ana.page.getByText(`MOP-${reference}`)).toBeVisible()
  await uploadMissing(ana.page)
  await shot(ana.page, '06-fees')
  await ana.page.getByRole('button', { name: 'I have paid' }).click()
  await expect(ana.page.getByRole('button', { name: 'I have paid' })).toBeHidden()

  // --- Technician: confirm payment, issue (art. 26) ----------------------------------------------------
  await tina.page.reload()
  await tina.page.getByRole('button', { name: 'Confirm payment' }).click()
  await tina.page.getByRole('button', { name: 'Issue licence' }).click()
  await expect(tina.page.getByText('Licence (PDF)')).toBeVisible()

  // --- Applicant: licence and site notice (arts. 26, 27) ---------------------------------------------------
  // The applicant finds the case again from "My applications", under "Needs you" (start works, art. 30).
  await ana.page.getByRole('link', { name: 'My applications' }).click()
  await expect(ana.page.locator('section', { has: ana.page.getByRole('heading', { name: 'Needs you' }) })
    .getByRole('link', { name: reference })).toBeVisible()
  await shot(ana.page, '07a-my-applications')
  await expect(ana.page.getByRole('link', { name: reference })).toHaveAttribute('href', `/applications/${id}`)
  await ana.page.getByRole('link', { name: reference }).click()
  await status(ana.page, 'Licence issued')
  await expect(ana.page.getByText('Certificate of rights to the land').first()).toBeVisible()
  // History notes are translated words, never codes such as "landCert" or "FULL".
  await expect(ana.page.locator('ol li p').filter({ hasText: /^([a-z]+[A-Z][A-Za-z]*|[A-Z_]+)$/ })).toHaveCount(0)
  await shot(ana.page, '07-licence-issued')
  const licenceNumber = (await ana.page.locator('body').textContent())!.match(/LIC-\d{4}-\d{4}/)![0]
  const fingerprints: Record<string, string> = {}
  for (const name of ['Licence (PDF)', 'Site notice (PDF)']) {
    const href = (await ana.page.getByRole('link', { name }).getAttribute('href'))!
    const res = await ana.ctx.request.get(href)
    expect(res.status(), name).toBe(200)
    expect(res.headers()['content-type']).toContain('application/pdf')
    fingerprints[name] = res.headers()['x-document-sha256']
    // archived at issue: a second download is the same bytes
    expect((await ana.ctx.request.get(href)).headers()['x-document-sha256'], name).toBe(fingerprints[name])
  }

  // --- Anyone: public check, initials only (R11, privacy) ------------------------------------------------
  const anon = await session(browser)
  await anon.page.goto(`/verify/${licenceNumber}`)
  await expect(anon.page.getByText('Valid licence')).toBeVisible()
  await expect(anon.page.getByText('A. M. X.')).toBeVisible()
  await expect(anon.page.getByText('Ana Maria Ximenes')).toHaveCount(0)
  await expect(anon.page.getByText(fingerprints['Licence (PDF)'])).toBeVisible() // a copy can be checked
  await shot(anon.page, '08-public-check')

  // --- Holder: works (arts. 25, 30) and final inspection request (art. 38) --------------------------------
  await expect(ana.page.getByText('18 months')).toBeVisible()
  await ana.page.getByRole('button', { name: 'Record start of works' }).click()
  await status(ana.page, 'Works in progress')
  await ana.page.getByLabel('Why (optional)').fill('Waiting for cement')
  await ana.page.getByRole('button', { name: 'Works stopped', exact: true }).click()
  await expect(ana.page.getByText(/Works stopped since/)).toBeVisible()
  await ana.page.getByRole('button', { name: 'Works resumed' }).click()
  // art. 30: one extension of the works period, at most half (18 months -> up to 9); the technician grants it
  await ana.page.getByLabel('Reason', { exact: true }).fill('Rainy season')
  await ana.page.getByRole('button', { name: 'Ask for more time' }).click()
  await tina.page.goto(`/officer/applications/${id}`)
  await expect(tina.page.getByLabel('Months to add (at most 9)')).toHaveValue('9')
  await tina.page.getByRole('button', { name: 'Grant extension' }).click()
  await ana.page.reload()
  await expect(ana.page.getByText('Extension granted: 9 more months.', { exact: false })).toBeVisible()
  await uploadMissing(ana.page) // as-built drawings, site logbook, final declaration
  await shot(ana.page, '09-works')
  await ana.page.getByRole('button', { name: 'Works finished — request final inspection' }).click()
  await status(ana.page, 'Inspection requested')

  // --- Technician: schedules the inspection at least 15 working days ahead (art. 38) ----------------------
  await tina.page.reload()
  const inThirtyDays = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10)
  await tina.page.getByLabel('Inspection date').fill(inThirtyDays)
  await tina.page.getByLabel('Committee (who inspects)').fill('Eng. T. (MOP)')
  await tina.page.getByRole('button', { name: 'Schedule' }).click()
  await expect(tina.page.getByRole('button', { name: 'Works conform — approve' })).toBeVisible()
  await shot(tina.page, '10-inspection-scheduled')
  // The result can only be recorded on the day (art. 39); that and the use licence are covered by WorksIT.
  await ana.page.reload()
  await expect(ana.page.getByText(/Inspection on .* · Eng\. T\. \(MOP\)/)).toBeVisible()

  // --- Holder: notices in the app (owner's choice; SMS / email senders later) --------------------------------
  await ana.page.getByRole('link', { name: /^Notifications/ }).click()
  await expect(ana.page.getByText(new RegExp(`${reference}: final inspection set for`))).toBeVisible()
  await expect(ana.page.getByText(`${reference}: works-period extension granted.`)).toBeVisible()
  await shot(ana.page, '12-notifications')

  for (const s of [ana, tina, dina, anon]) expect(s.errors, 'uncaught errors in the page').toEqual([])
  await Promise.all([ana, tina, dina, anon].map((s) => s.ctx.close()))
})

test('legal administrator reads the legal settings and sees no cases (ADR 0016)', async ({ browser }) => {
  const lena = await session(browser, 'lena.legal')
  await lena.page.getByRole('link', { name: 'Legal settings' }).click()
  await expect(lena.page.getByRole('heading', { name: 'Legal settings' })).toBeVisible()
  await expect(lena.page.getByText('The 120 working days for the licence decision count from')).toBeVisible()
  await expect(lena.page.getByRole('link', { name: 'My applications' })).toHaveCount(0)
  expect(await lena.page.locator('body').innerText()).not.toMatch(/(?<![\w.])(rules|err|nav)\.[A-Za-z_]{3,}/m)
  await lena.page.evaluate(() => window.scrollTo(0, 0))
  await lena.page.screenshot({ path: `${SHOTS}/11-legal-settings.png`, fullPage: true })
  // a change is a new version, with its reason in the history (question 13: standard inspection committee)
  const committee = `Eng. T. (MOP), Arq. R. (Municipality) ${Date.now() % 10000}`
  await lena.page.locator('#committee').fill(committee)
  await lena.page.getByRole('button', { name: 'Save as a new version' }).click()
  await expect(lena.page.getByText('Write the reasons first.')).toBeVisible() // a reason is required
  await lena.page.getByLabel('Reason for the change (required)').fill('E2E: standard committee agreed with MOP')
  await lena.page.getByRole('button', { name: 'Save as a new version' }).click()
  await expect(lena.page.getByText('New version saved.')).toBeVisible()
  await expect(lena.page.getByText('E2E: standard committee agreed with MOP').first()).toBeVisible()
  await expect(lena.page.locator('#committee')).toHaveValue(committee)
  // the server, not the menu, keeps her out of cases
  expect((await lena.ctx.request.get('/api/applications')).status()).toBe(403)
  expect(lena.errors).toEqual([])
  await lena.ctx.close()
})

test('enforcement: stop order, confirmation, decision, fine, public status (Law 1/2025; DL 9/2022 art. 46)', async ({ browser }) => {
  const tina = await session(browser, 'tina.technician')
  const hana = await session(browser, 'hana.head')
  const dina = await session(browser, 'dina.director')
  // each role starts at its own page after login
  for (const s of [tina, hana, dina]) await expect(s.page).toHaveURL(/\/dashboard$/)
  await expect(tina.page.getByRole('heading', { name: 'Overview' })).toBeVisible()
  const shot = async (p: Page, n: string) => {
    expect(await p.locator('body').innerText(), n).not.toMatch(/(?<![\w.])(enf|err|notif|status|kind|visit|ev|val)\.[A-Za-z_.]{2,}/m)
    await p.evaluate(() => window.scrollTo(0, 0)) // a sticky header is drawn mid-image otherwise
    await p.screenshot({ path: `${SHOTS}/${n}.png`, fullPage: true })
  }

  // art. 4: the inspector issues the stop order
  await tina.page.getByRole('link', { name: 'Enforcement' }).click()
  await tina.page.getByRole('button', { name: 'New stop order' }).click()
  await tina.page.getByLabel('Cadastral number').fill('DIL-DAL-03044')
  await tina.page.getByLabel('Location').fill('Bairro Pite, Díli')
  await tina.page.getByLabel('Finding').selectOption('NOT_AS_APPROVED')
  await tina.page.getByLabel('Description (no names)').fill('Second floor not in the approved design')
  await tina.page.getByRole('button', { name: 'Issue stop order' }).click()
  await tina.page.waitForURL(/\/enforcement\/[0-9a-f-]{36}$/)
  await expect(tina.page.locator('h1')).toHaveText(/^EMB-/)
  const reference = (await tina.page.locator('h1').textContent())!.trim()
  expect(reference).toMatch(/^EMB-\d{4}-\d{4}$/)
  const res = await tina.ctx.request.get(tina.page.url().replace(/\/enforcement\//, '/api/enforcement/') + '/notice.pdf')
  expect(res.status()).toBe(200)
  expect(res.headers()['content-type']).toContain('application/pdf')
  fs.mkdirSync(SHOTS, { recursive: true })
  fs.writeFileSync(`${SHOTS}/stop-order-notice.pdf`, await res.body())

  // art. 5(3): the head of service confirms; the notice reached her inbox
  await hana.page.getByRole('link', { name: /^Notifications/ }).click()
  await expect(hana.page.getByText(new RegExp(`${reference}: new stop order to confirm by`))).toBeVisible()
  await hana.page.goto(tina.page.url())
  await hana.page.getByRole('button', { name: 'Confirm embargo' }).click()
  await expect(hana.page.getByText('Stop order confirmed').first()).toBeVisible()

  // art. 7(1): the same head of service decides (legal setting 17); the Director-General sees no decision card
  await dina.page.goto(tina.page.url())
  await expect(dina.page.getByText(/Waiting for the decision/)).toBeVisible()
  await hana.page.reload()
  await hana.page.getByLabel('Correct the works').check()
  await hana.page.getByLabel('Deadline for the offender').fill(new Date(Date.now() + 60 * 86_400_000).toISOString().slice(0, 10))
  await hana.page.locator('#e-note').fill('Remove the second floor or legalise it')
  await hana.page.getByRole('button', { name: 'Record decision' }).click()
  await expect(hana.page.getByText('Measure decided').first()).toBeVisible()

  // DL 9/2022 art. 46: a fine within the legal range
  await tina.page.reload()
  await tina.page.getByLabel('Offence').selectOption('NOT_AS_APPROVED')
  await tina.page.getByLabel('Amount (US$)').fill('1500')
  await tina.page.getByLabel("Offender's name (not public)").fill('Joaquim Pereira')
  await tina.page.locator('#f-reasons').fill('Second floor built without approval')
  await tina.page.getByRole('button', { name: 'Issue fine' }).click()
  await expect(tina.page.getByText('US$ 1,500 · Works not as approved')).toBeVisible()
  await expect(tina.page.getByText(`MOP-${reference}-1`)).toBeVisible() // payment reference
  const fineHref = (await tina.page.getByRole('link', { name: 'Fine notice (PDF)' }).getAttribute('href'))!
  const fineRes = await tina.ctx.request.get(fineHref)
  expect(fineRes.status()).toBe(200)
  fs.writeFileSync(`${SHOTS}/fine-notice.pdf`, await fineRes.body())
  // Law 1/2025 art. 5(1)-(2) and 5(6): the rest of the report and the owner's notice (names: staff only)
  await tina.page.getByLabel('Date and time of the finding').fill(new Date(Date.now() - 26 * 3_600_000).toISOString().slice(0, 16))
  await tina.page.getByLabel('Witnesses (names, optional)').fill('M. Soares')
  await tina.page.getByLabel('State of the works').fill('Second floor roofed; workers on site')
  await tina.page.getByRole('button', { name: 'Save report' }).click()
  await expect(tina.page.getByText('Second floor roofed; workers on site').first()).toBeVisible()
  await expect(tina.page.getByText(/property owner has not been notified yet/)).toBeVisible()
  await tina.page.getByLabel('Name of the person who received it').fill('J. Belo')
  await tina.page.getByRole('button', { name: 'Record notice' }).click()
  await expect(tina.page.getByText('J. Belo')).toBeVisible()
  await expect(tina.page.getByText(/property owner has not been notified yet/)).toHaveCount(0)
  // art. 15: a hierarchical appeal is recorded by the inspector, decided by the head of service
  await tina.page.getByLabel('Type', { exact: true }).selectOption('HIERARCHICAL_APPEAL')
  await tina.page.getByLabel('What is challenged').fill('The decision to correct the works')
  await tina.page.getByRole('button', { name: 'Record', exact: true }).click()
  await expect(tina.page.getByText('The decision to correct the works')).toBeVisible()
  await hana.page.reload()
  await hana.page.getByLabel('Outcome').selectOption('REJECTED')
  await hana.page.getByPlaceholder('Reasons (required)').fill('No grounds: the floor is not in the approved design')
  await hana.page.getByRole('button', { name: 'Record outcome' }).click()
  await expect(hana.page.getByText('No grounds: the floor is not in the approved design')).toBeVisible()
  await expect(hana.page.getByRole('button', { name: 'Record outcome' })).toHaveCount(0)
  await tina.page.reload()
  await expect(tina.page.getByText('J. Belo')).toBeVisible()
  const publicText = await (await tina.ctx.request.get(`/api/public/stop-orders/${reference}`)).text()
  expect(publicText).not.toContain('Belo')
  expect(publicText).not.toContain('Soares')

  // Sprint 10 (ADR 0019): the inspector visits the site from the agenda, with GPS, checklist and a photo (EXIF dropped)
  await tina.ctx.grantPermissions(['geolocation'])
  await tina.ctx.setGeolocation({ latitude: -8.5569, longitude: 125.5603, accuracy: 9 })
  await tina.page.getByRole('link', { name: 'Site visits' }).click()
  await tina.page.locator('li', { hasText: reference }).getByRole('link', { name: 'Record a visit' }).click()
  await tina.page.getByRole('button', { name: 'Use my location' }).click()
  await expect(tina.page.getByText('-8.55690, 125.56030')).toBeVisible()
  await tina.page.getByRole('group', { name: 'Works stopped (stop order)' }).getByText('OK', { exact: true }).click()
  await tina.page.getByRole('group', { name: 'Site notice displayed' }).getByText('Not OK').click()
  await tina.page.getByLabel('Notes').fill('Works stopped; stop-order notice not posted at the gate')
  await tina.page.locator('input[type=file]').setInputFiles(png('site'))
  await expect(tina.page.getByAltText('Photo 1')).toBeVisible()
  await shot(tina.page, '15-site-visit')
  await tina.page.getByRole('button', { name: 'Save visit' }).click()
  await tina.page.waitForURL(/\/enforcement\/[0-9a-f-]{36}$/)
  await expect(tina.page.getByText('Site notice displayed: Not OK')).toBeVisible()
  await expect(tina.page.getByAltText('Photo 1')).toBeVisible()
  const photoSrc = (await tina.page.getByAltText('Photo 1').getAttribute('src'))!
  const photo = await tina.ctx.request.get(photoSrc)
  expect(photo.status()).toBe(200)
  expect(photo.headers()['content-type']).toBe('image/png')

  await expect(tina.page.getByText('NOT_AS_APPROVED')).toHaveCount(0) // history notes in words
  await expect(tina.page.getByText('Visit saved')).toBeHidden({ timeout: 15_000 }) // keep the message out of the manual's picture
  await shot(tina.page, '13-enforcement-case')

  // anyone: the QR on the notice opens the public status, with no names
  const anon = await session(browser)
  await anon.page.goto(`/stop-orders/${reference}`)
  await expect(anon.page.getByText('MOP has decided a measure.')).toBeVisible()
  await expect(anon.page.getByText('Joaquim')).toHaveCount(0)
  await expect(anon.page.getByText('Second floor')).toHaveCount(0)
  await shot(anon.page, '14-stop-order-public')

  for (const s of [tina, hana, dina, anon]) expect(s.errors).toEqual([])
  await Promise.all([tina, hana, dina, anon].map((s) => s.ctx.close()))
})

test('inspector offline: a visit with a stop order and a photo is kept on the phone and sent when the network returns (ADR 0022)', async ({ browser }) => {
  const tina = await session(browser, 'tina.technician')
  const { page, ctx } = tina
  await page.getByRole('link', { name: 'Site visits' }).click()
  await page.getByRole('link', { name: 'Visit another site' }).click()
  await expect(page.getByRole('group', { name: 'Site safety' })).toBeVisible() // the checklist is loaded (and saved for offline)

  await ctx.setOffline(true) // the signal drops on site; the page stays open
  await page.getByLabel('Cadastral number').fill('DIL-DAL-07077')
  await page.getByRole('group', { name: 'Site safety' }).getByText('Not OK').click()
  await page.getByLabel('Notes').fill('Offline visit')
  await page.locator('input[type=file]').setInputFiles(png('offline'))
  await page.getByRole('checkbox', { name: /Order the works to stop/ }).check()
  await page.getByLabel('Location').fill('Bairro Pite, Díli')
  await page.getByLabel('Description (no names)').fill('Foundations dug, no licence')
  await page.getByRole('button', { name: 'Save visit' }).click()
  await expect(page.getByText('1 visit(s) waiting to be sent from this phone')).toBeVisible()
  await expect(page.getByText('Photos: 1')).toBeVisible()

  await ctx.setOffline(false) // signal is back: sent by itself, nothing pressed
  await expect(page.getByText('1 visit(s) sent').first()).toBeVisible({ timeout: 30_000 })
  await expect(page.getByText('1 visit(s) waiting to be sent from this phone')).toHaveCount(0)

  await page.getByRole('link', { name: 'Enforcement' }).click()
  await page.getByRole('searchbox').fill('DIL-DAL-07077')
  await expect(page.getByRole('cell', { name: 'DIL-DAL-07077' }).first()).toBeVisible()
  expect(tina.errors).toEqual([])
  await ctx.close()
})

test('logout also ends the Keycloak session: the next login asks for the password again', async ({ browser }) => {
  const { page, ctx, errors } = await session(browser, 'ana.applicant')
  await page.getByRole('button', { name: 'Account' }).click()
  await page.getByRole('menuitem', { name: 'Log out' }).click()
  // Keycloak may ask "Do you want to log out?" (we send no ID token in the URL, rule 6): confirm it
  const confirm = page.locator('#kc-logout')
  const back = page.getByRole('button', { name: 'Log in', exact: true })
  await expect(confirm.or(back)).toBeVisible()
  if (await confirm.isVisible()) await confirm.click()
  await expect(back).toBeVisible()
  await back.click()
  await expect(page.locator('#username')).toBeVisible() // Keycloak asks again: no silent sign-in
  expect(errors).toEqual([])
  await ctx.close()
})

test('system administrator: status, create a user with a one-time password, the person signs in and must change it, then disabled (ADR 0028)', async ({ browser }) => {
  const sam = await session(browser, 'sam.admin')
  await expect(sam.page).toHaveURL(/\/system\/status$/)
  await expect(sam.page.getByText('All services working')).toBeVisible()
  for (const name of ['Database', 'Document store', 'Virus scanner', 'Sign-in service (Keycloak)']) {
    await expect(sam.page.getByText(name, { exact: true })).toBeVisible()
  }

  // ADR 0031: general settings: the name and logo change for everyone, and go back
  await sam.page.getByRole('link', { name: 'General settings' }).click()
  await sam.page.getByLabel('Application name').fill('e-Lisensa MOP')
  await sam.page.getByRole('button', { name: 'Save settings' }).click()
  await expect(sam.page.getByText('Saved')).toBeVisible()
  await sam.page.locator('input[type=file]').setInputFiles(png('logo'))
  await expect(sam.page.getByText('Logo uploaded by an administrator.')).toBeVisible()
  const visitor = await session(browser)
  await visitor.page.goto('/')
  await expect(visitor.page.getByRole('banner').getByText('e-Lisensa MOP')).toBeVisible()
  await expect(visitor.page.getByRole('banner').locator('img').first()).toHaveAttribute('src', /\/api\/public\/branding\/logo\?v=\d+/)
  await visitor.ctx.close()
  await sam.page.getByRole('button', { name: 'Back to the default logo' }).click()
  await expect(sam.page.getByText('Default logo.')).toBeVisible()
  await sam.page.getByLabel('Application name').fill('e-Lisensa')
  await sam.page.getByRole('button', { name: 'Save settings' }).click()

  const username = `e2e.tech.${Date.now().toString(36)}`
  await sam.page.getByRole('link', { name: 'Users & roles' }).click()
  await sam.page.getByRole('button', { name: 'New user' }).click()
  await sam.page.getByLabel('First name').fill('Teresa')
  await sam.page.getByLabel('Last name').fill('Test')
  await sam.page.getByLabel('Username', { exact: true }).fill(username)
  await sam.page.getByLabel(/MOP technician/).check()
  await sam.page.getByRole('button', { name: 'Create user' }).click()
  const password = (await sam.page.getByLabel('Temporary password').textContent())!.trim()
  expect(password).toHaveLength(16)
  await sam.page.getByRole('button', { name: 'I have noted it, close' }).click()
  await sam.page.getByRole('searchbox').fill(username)
  await expect(sam.page.getByText(username)).toBeVisible()

  // the new person signs in with the one-time password; Keycloak makes them choose their own
  const teresa = await session(browser)
  await teresa.page.goto('/')
  await teresa.page.getByRole('button', { name: 'Log in', exact: true }).click()
  await teresa.page.locator('#username').fill(username)
  await teresa.page.locator('#password').fill(password)
  await teresa.page.locator('#kc-login').click()
  await teresa.page.locator('#password-new').fill('Chosen-by-Teresa-2026')
  await teresa.page.locator('#password-confirm').fill('Chosen-by-Teresa-2026')
  await teresa.page.locator('input[type=submit], button[type=submit]').first().click()
  await expect(teresa.page).toHaveURL(/\/dashboard$/) // a technician starts at the overview
  await expect(teresa.page.getByRole('link', { name: 'Work queue' })).toBeVisible()
  await expect(teresa.page.getByRole('link', { name: 'Users & roles' })).toHaveCount(0)

  // the administrator disables the account, with a reason; it shows in the audit log
  await sam.page.getByRole('button', { name: new RegExp(`Teresa Test`) }).click()
  await sam.page.getByLabel('Reasons (required)').fill('End of the end-to-end test')
  await sam.page.getByRole('button', { name: 'Disable', exact: true }).click()
  await expect(sam.page.getByText('Disabled', { exact: true })).toBeVisible()
  await sam.page.getByRole('link', { name: 'Audit log' }).click()
  await sam.page.getByRole('searchbox').fill(username)
  await expect(sam.page.getByText('User created')).toBeVisible()
  await expect(sam.page.getByText('Account disabled')).toBeVisible()
  await expect(sam.page.getByText(password)).toHaveCount(0) // never in the trail

  for (const s of [sam, teresa]) expect(s.errors).toEqual([])
  await Promise.all([sam.ctx.close(), teresa.ctx.close()])
})

test('first visit: one notice bar (essential cookies, not legal advice), links to privacy and disclaimer, gone once OK (ADR 0033)', async ({ browser }) => {
  const ctx = await browser.newContext()
  await ctx.addInitScript(() => { try { localStorage.setItem('elisensa.lang', 'en') } catch { /* ignore */ } })
  const page = await ctx.newPage()
  await page.goto('/')
  const bar = page.getByRole('region', { name: 'Notice about cookies and information' })
  await expect(bar).toBeVisible()
  await expect(bar.getByText('Essential cookies only.')).toBeVisible()
  await bar.getByRole('link', { name: 'Privacy & cookies' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Privacy & cookies' })).toBeVisible()
  await expect(page.getByText('JSESSIONID')).toBeVisible()
  await page.getByRole('region', { name: 'Notice about cookies and information' }).getByRole('button', { name: 'OK, understood' }).click()
  await expect(page.getByRole('region', { name: 'Notice about cookies and information' })).toHaveCount(0)
  await page.goto('/')
  await expect(page.getByRole('region', { name: 'Notice about cookies and information' })).toHaveCount(0) // remembered
  const cookies = await ctx.cookies()
  expect(cookies.filter((c) => !['JSESSIONID', 'XSRF-TOKEN'].includes(c.name))).toEqual([]) // nothing else is set
  await ctx.close()
})
