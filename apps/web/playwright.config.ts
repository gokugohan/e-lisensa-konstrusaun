import { defineConfig } from '@playwright/test'

/**
 * End-to-end smoke test against the real local stack (dev only):
 * API on :8080 (local Postgres), Keycloak on :8180, SeaweedFS + ClamAV, and the Vite dev server on :5173.
 * Start them first (see README.md), then `npm run e2e`.
 * Uses the Edge that ships with Windows (channel msedge), so no browser download is needed.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 5 * 60_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173',
    channel: process.env.E2E_CHANNEL ?? 'msedge',
    locale: 'en-GB',
    actionTimeout: 30_000,
    navigationTimeout: 30_000,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
})
