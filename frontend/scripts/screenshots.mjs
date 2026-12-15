/**
 * Regenerates the design screenshots in docs/design/screens/ from the mock app.
 *
 *   npm run screenshots                 # every page, both sizes, both themes
 *   npm run screenshots -- --changed    # only the pages this branch's changes touch (see PAGES below)
 *   options: --only=phone|desktop, --pages=dashboard,status (with --changed, narrows its pick),
 *            --base=<ref> to compare with a branch other than origin/main,
 *            --report to rebuild index.html (below) without taking any screenshots
 *
 * Desktop: 1440 × 900 viewport, 1x. Phone: 375 × 812, 2x, touch, full page. Both themes.
 * Files are named <page>-<desktop|phone>-<light|dark>.png. It starts the mock app (vite --mode mock) on
 * a free port and stops it afterwards. Set BASE_URL to use a mock app that's already running instead,
 * e.g. BASE_URL=http://localhost:5173 with `MOCK_NOW=2026-12-14T10:30:00Z npm run dev:mock`. Never point
 * it at the real backend.
 *
 * The clock is fixed at SCREENSHOT_TIME, in the mock data (MOCK_NOW) and in the browser, so "4m ago",
 * dates and market hours come out the same on every run and an image only changes when the UI does.
 * An image is rewritten only when its pixels differ from the one on disk. Afterwards, if any images
 * differ from origin/main, docs/design/screens/before-after.md (gitignored) gets a before/after table
 * of them to paste into the PR description, and docs/design/screens/index.html (gitignored) shows
 * every screenshot by page, what differs from origin/main (with its before image) and what this run found.
 */
import { mkdir, readdir, rm, writeFile } from 'node:fs/promises'
import { basename, dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'
import {
  beforeAfterTable,
  changedFrontendFiles,
  currentBranch,
  extractBefores,
  imagesChangedFrom,
  pagesForFiles,
} from './screenshots/changes.mjs'
import { compareWithFile, percent } from './screenshots/compare.mjs'
import { startMockServer } from './screenshots/mock-server.mjs'
import { writeReport } from './screenshots/report.mjs'

const FRONTEND = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const OUT = resolve(FRONTEND, '../docs/design/screens')
const TABLE = resolve(OUT, 'before-after.md')
const REPORT = resolve(OUT, 'index.html')
const BEFORES = resolve(OUT, '.before')
let BASE_URL = process.env.BASE_URL
// A weekday morning in London, while the markets are open. Changing it changes every image.
const SCREENSHOT_TIME = '2026-12-14T10:30:00Z'

// The pages to shoot. With --changed, a changed file picks a page when it's the page's `source` or
// something the source imports (followed through src/), e.g. src/pages/StatusPage.tsx -> status.
const PAGES = [
  { name: 'dashboard', path: '/', source: 'src/pages/DashboardPage.tsx' },
  { name: 'watchlist', path: '/watchlist', source: 'src/pages/WatchlistPage.tsx' },
  { name: 'company', path: '/company/HSBA.L', source: 'src/pages/CompanyPage.tsx' },
  { name: 'account', path: '/account', source: 'src/pages/AccountPage.tsx' },
  { name: 'status', path: '/status', source: 'src/pages/StatusPage.tsx' },
  // Signed out: the mock data restarts, so this runs last and signs back in afterwards.
  { name: 'login', path: '/', auth: 'signed-out', source: 'src/pages/LoginPage.tsx' },
]
// Changes that pick every page: the shell around the pages and everything it imports (header, nav,
// tab bar), plus these files (paths relative to frontend/). Anything else, e.g. tests or the
// Performance page, which has no screenshot, picks none.
const SHELL = 'src/App.tsx'
const ALL_PAGES = [
  { match: /^src\/styles\/|^src\/index\.css$/, why: 'shared CSS' },
  { match: /^src\/main\.tsx$|^index\.html$|^public\/|^src\/assets\//, why: 'app entry, fonts and assets' },
  { match: /^src\/mocks\//, why: 'mock data' },
  { match: /^scripts\/screenshots/, why: 'the screenshot script' },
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
if (args.only && !SIZES[args.only]) fail(`--only must be one of: ${Object.keys(SIZES).join(', ')}`)
const base = args.base ?? 'origin/main'
const sizes = args.only ? [args.only] : Object.keys(SIZES)
const named = args.pages?.split(',')
const unknown = named?.filter((n) => !PAGES.some((p) => p.name === n)) ?? []
if (unknown.length) fail(`Unknown page: ${unknown.join(', ')}. Pages: ${PAGES.map((p) => p.name).join(', ')}`)

function fail(message) {
  console.error(message)
  process.exit(1)
}

/** The pages to shoot: all, --pages, and/or the ones --changed picks (printing why). */
function selectPages() {
  let pages = named ? PAGES.filter((p) => named.includes(p.name)) : PAGES
  if (!args.changed) return pages

  const files = changedFrontendFiles(FRONTEND, base)
  const { all, byPage, ignored } = pagesForFiles(files, {
    frontendDir: FRONTEND,
    pages: PAGES,
    allPages: ALL_PAGES,
    shell: SHELL,
  })
  console.log(`--changed: ${files.length} frontend file${files.length === 1 ? '' : 's'} changed since ${base}`)
  for (const [file, why] of all) console.log(`  ${'all pages'.padEnd(10)} ${file} (${why})`)
  for (const [name, hits] of byPage) {
    for (const [file, why] of hits) console.log(`  ${name.padEnd(10)} ${file} (${why})`)
  }
  if (ignored.length) console.log(`  ${'no page'.padEnd(10)} ${ignored.join(', ')}`)
  if (!all.length) pages = pages.filter((p) => byPage.has(p.name))
  if (named) console.log(`--pages=${args.pages} narrows it down.`)
  return pages
}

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
  return { ...result, file: basename(file), percent: result.ratio === undefined ? undefined : percent(result.ratio) }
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
  if (args.report) {
    await writeBeforeAfter()
    return
  }
  const pages = selectPages()
  if (!pages.length) {
    console.log(
      args.changed ? 'No screenshot pages are affected by these changes. Nothing to do.' : 'No pages selected.',
    )
    return
  }
  console.log(`Shooting: ${pages.map((p) => p.name).join(', ')}`)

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
  let results
  try {
    await mkdir(OUT, { recursive: true })
    results = await shootAll(pages)
    printTotals(results)
  } finally {
    await server?.stop()
  }
  await writeBeforeAfter(results)
}

const fromRoot = (path) => path.slice(resolve(FRONTEND, '..').length + 1)

/**
 * Writes before-after.md for the images that now differ from the base branch (or removes a stale
 * one), then the index.html report of every screenshot. `results` are this run's, if it shot any.
 */
async function writeBeforeAfter(results = []) {
  let images = []
  try {
    images = imagesChangedFrom(OUT, base)
  } catch (e) {
    console.log(`Can't compare with ${base}: ${e instanceof Error ? e.message : e}`)
  }
  if (!images.length) {
    await rm(TABLE, { force: true })
    console.log(`No images differ from ${base}, so there is no before-after.md.`)
  } else {
    await writeFile(TABLE, beforeAfterTable(OUT, images, base))
    console.log(
      `Wrote ${fromRoot(TABLE)}: ${images.length} image${images.length === 1 ? '' : 's'} that differ from ${base}.`,
    )
    console.log('Commit and push them, then paste the table into the PR description.')
  }

  const befores = images.length ? extractBefores(OUT, images, base, BEFORES) : new Map()
  if (!images.length) await rm(BEFORES, { recursive: true, force: true })
  await writeReport(REPORT, {
    pages: PAGES,
    sizes: Object.keys(SIZES),
    base,
    branch: currentBranch(OUT),
    diffs: new Map(images.map((i) => [i.file, i.isNew ? 'new' : 'changed'])),
    befores: new Map([...befores].map(([file, path]) => [file, path.slice(OUT.length + 1)])),
    lastRun: new Map(results.map((r) => [r.file, r])),
    existing: new Set((await readdir(OUT)).filter((f) => f.endsWith('.png'))),
  })
  console.log(`Report: file://${REPORT}`)
}

async function shootAll(pages) {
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
