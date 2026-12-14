import { defineConfig, devices } from '@playwright/test'
import { BASE_URL } from './e2e/stack'

/**
 * Browser smoke tests against the real app (production image + Postgres) from compose.e2e.yaml.
 * Run with `npm run e2e`. Tests share one seeded database, so they run in order on one worker:
 * first sign-in sets the password, the main suite reuses that session, and sign-out runs last.
 */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  globalSetup: './e2e/global-setup.ts',
  globalTeardown: './e2e/global-teardown.ts',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 30_000,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: BASE_URL,
    timezoneId: 'Europe/London',
    locale: 'en-GB',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'first-sign-in', testMatch: 'first-sign-in.e2e.ts', use: { ...devices['Desktop Chrome'] } },
    {
      name: 'app',
      testIgnore: ['first-sign-in.e2e.ts', 'sign-out.e2e.ts', 'mobile.e2e.ts'],
      dependencies: ['first-sign-in'],
      use: { ...devices['Desktop Chrome'], storageState: 'e2e/.auth/session.json' },
    },
    {
      // iPhone viewport and touch, in Chromium (the layout checks don't need WebKit).
      name: 'mobile',
      testMatch: 'mobile.e2e.ts',
      dependencies: ['first-sign-in'],
      use: { ...devices['iPhone 15'], browserName: 'chromium', storageState: 'e2e/.auth/session.json' },
    },
    {
      name: 'sign-out',
      testMatch: 'sign-out.e2e.ts',
      dependencies: ['app', 'mobile'],
      use: { ...devices['Desktop Chrome'], storageState: 'e2e/.auth/session.json' },
    },
  ],
})
