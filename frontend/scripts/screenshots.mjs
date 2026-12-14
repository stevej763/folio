/**
 * Regenerates the design screenshots in docs/design/screens/ from the mock app.
 *
 *   npm run dev:mock          # in one terminal
 *   npm run screenshots       # in another; options: --only=phone|desktop, --pages=dashboard,status
 *
 * Desktop: 1440 × 900 viewport, 1x. Phone: 375 × 812, 2x, touch, full page. Both themes.
 * Files are named <page>-<desktop|phone>-<light|dark>.png. Uses the mock data (?mock=reset), so run it
 * against `npm run dev:mock`, not the real backend. BASE_URL overrides http://localhost:5173.
 */
import { mkdir } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'

const BASE_URL = process.env.BASE_URL ?? 'http://localhost:5173'
const OUT = resolve(dirname(fileURLToPath(import.meta.url)), '../../docs/design/screens')

const PAGES = [
  { name: 'dashboard', path: '/' },
  { name: 'watchlist', path: '/watchlist' },
  { name: 'company', path: '/company/VOD.L' },
  { name: 'account', path: '/account' },
  { name: 'status', path: '/status' },
  // Signed out: the mock data restarts, so this runs last and signs back in afterwards.
  { name: 'login', path: '/', auth: 'signed-out' },
]

const SIZES = {
  desktop: { viewport: { width: 1440, height: 900 }, deviceScaleFactor: 1, fullPage: false },
  phone: {
    viewport: { width: 375, height: 812 },
    deviceScaleFactor: 2,
    isMobile: true,
    hasTouch: true,
    fullPage: true,
  },
}

const args = Object.fromEntries(
  process.argv.slice(2).map((a) => {
    const [k, v] = a.replace(/^--/, '').split('=')
    return [k, v ?? 'true']
  }),
)
const sizes = args.only ? [args.only] : Object.keys(SIZES)
const pages = args.pages ? PAGES.filter((p) => args.pages.split(',').includes(p.name)) : PAGES

async function shoot(browser, size, theme, pageDef) {
  const { fullPage, ...options } = SIZES[size]
  const context = await browser.newContext({
    ...options,
    locale: 'en-GB',
    timezoneId: 'Europe/London',
    reducedMotion: 'reduce', // stops the ticker and pulses, so screenshots are stable
    colorScheme: theme,
  })
  await context.addInitScript((t) => localStorage.setItem('folio-theme', t), theme)
  const page = await context.newPage()
  // ?mock=reset (or ?auth=…) sets the scenario and redirects to the path.
  const query = pageDef.auth ? `auth=${pageDef.auth}` : 'mock=reset'
  await page.goto(`${BASE_URL}${pageDef.path}?${query}`)
  await page.waitForLoadState('networkidle')
  await page
    .locator('.state-loading, [aria-busy="true"]')
    .first()
    .waitFor({ state: 'detached' })
    .catch(() => {})
  await page.evaluate(() => document.fonts.ready)
  const file = resolve(OUT, `${pageDef.name}-${size}-${theme}.png`)
  await page.screenshot({ path: file, fullPage })
  await context.close()
  console.log(`  ${file}`)
}

async function main() {
  try {
    await fetch(BASE_URL)
  } catch {
    console.error(`Nothing at ${BASE_URL}. Start the mock app first: npm run dev:mock`)
    process.exit(1)
  }
  await mkdir(OUT, { recursive: true })
  const browser = await chromium.launch()
  try {
    for (const pageDef of pages) {
      for (const size of sizes) {
        for (const theme of ['light', 'dark']) await shoot(browser, size, theme, pageDef)
      }
    }
  } finally {
    // Leave the mock app signed in for whoever uses it next.
    if (pages.some((p) => p.auth)) await fetch(`${BASE_URL}/?auth=signed-in`, { redirect: 'manual' }).catch(() => {})
    await browser.close()
  }
}

await main()
