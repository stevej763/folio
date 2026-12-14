/**
 * Regenerates the design screenshots in docs/design/screens/ from the mock app.
 *
 *   npm run screenshots       # options: --only=phone|desktop, --pages=dashboard,status
 *
 * Desktop: 1440 × 900 viewport, 1x. Phone: 375 × 812, 2x, touch, full page. Both themes.
 * Files are named <page>-<desktop|phone>-<light|dark>.png. It starts the mock app (vite --mode mock) on
 * a free port and stops it afterwards. Set BASE_URL to use a mock app that's already running instead,
 * e.g. BASE_URL=http://localhost:5173 with `MOCK_NOW=2026-12-14T10:30:00Z npm run dev:mock`. Never point
 * it at the real backend.
 *
 * The clock is fixed at SCREENSHOT_TIME, in the mock data (MOCK_NOW) and in the browser, so "4m ago",
 * dates and market hours come out the same on every run and an image only changes when the UI does.
 */
import { mkdir, writeFile } from 'node:fs/promises'
import { basename, dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'
import { compareWithFile, percent } from './screenshots/compare.mjs'
import { startMockServer } from './screenshots/mock-server.mjs'

const FRONTEND = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const OUT = resolve(FRONTEND, '../docs/design/screens')
let BASE_URL = process.env.BASE_URL
// A weekday morning in London, while the markets are open. Changing it changes every image.
const SCREENSHOT_TIME = '2026-12-14T10:30:00Z'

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
  await context.clock.setFixedTime(new Date(SCREENSHOT_TIME))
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
  const buffer = await page.screenshot({ fullPage })
  await context.close()
  const file = resolve(OUT, `${pageDef.name}-${size}-${theme}.png`)
  const result = await compareWithFile(file, buffer)
  if (result.status !== 'unchanged') await writeFile(file, buffer)
  console.log(`  ${basename(file).padEnd(30)} ${describe(result)}`)
  return result
}

function describe(result) {
  switch (result.status) {
    case 'new':
      return 'new'
    case 'resized':
      return `changed (size ${result.from} -> ${result.to})`
    case 'changed':
      return `changed (${percent(result.ratio)} of pixels)`
    default:
      return 'unchanged'
  }
}

function printTotals(results) {
  const count = (status) => results.filter((r) => r.status === status).length
  const changed = count('changed') + count('resized')
  console.log(
    `\n${results.length} screenshots: ${changed} changed, ${count('new')} new, ${count('unchanged')} unchanged`,
  )
}

async function main() {
  let server
  if (BASE_URL) {
    try {
      await fetch(BASE_URL)
    } catch {
      console.error(`Nothing at BASE_URL=${BASE_URL}. Start the mock app (npm run dev:mock), or unset BASE_URL.`)
      process.exit(1)
    }
    console.log(`Using the mock app at ${BASE_URL}. Start it with MOCK_NOW=${SCREENSHOT_TIME} for comparable images.`)
  } else {
    server = await startMockServer(FRONTEND, { MOCK_NOW: SCREENSHOT_TIME })
    BASE_URL = server.url
    console.log(`Started the mock app at ${BASE_URL}`)
  }
  try {
    await mkdir(OUT, { recursive: true })
    printTotals(await shootAll())
  } finally {
    await server?.stop()
  }
}

async function shootAll() {
  const browser = await chromium.launch()
  const results = []
  try {
    for (const pageDef of pages) {
      for (const size of sizes) {
        for (const theme of ['light', 'dark']) results.push(await shoot(browser, size, theme, pageDef))
      }
    }
    return results
  } finally {
    // Leave a shared mock app (BASE_URL) signed in for whoever uses it next.
    if (pages.some((p) => p.auth)) await fetch(`${BASE_URL}/?auth=signed-in`, { redirect: 'manual' }).catch(() => {})
    await browser.close()
  }
}

await main().catch((e) => {
  console.error(`\nScreenshots failed: ${e instanceof Error ? e.message : e}`)
  process.exitCode = 1
})
