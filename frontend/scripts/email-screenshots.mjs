/**
 * Screenshots every email in docs/design/emails/, from the sample data the backend renders.
 *
 *   npm run screenshots:emails                 # renders the emails (./gradlew renderEmails), then shoots them
 *   options: --only=phone|desktop, --emails=daily,weekly (sample names), --no-render to shoot what's
 *            already in backend/build/emails/, --base=<ref> to compare with a branch other than origin/main
 *
 * Desktop: 800 px wide (a mail client's reading pane). Phone: 375 px wide. Both 2x, so a one-character
 * change is well over compare.mjs's noise allowance; full page; light only (the emails set their own
 * colours). Files are named <sample>-<desktop|phone>.png. Like
 * `npm run screenshots`, an image is rewritten only when its pixels differ from the one on disk, images of
 * samples that no longer exist are deleted, and docs/design/emails/before-after.md (gitignored) gets a
 * before/after table of the images that differ from origin/main, to paste into the PR description.
 */
import { execFileSync } from 'node:child_process'
import { mkdir, readdir, rm, writeFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { chromium } from '@playwright/test'
import { beforeAfterTable, imagesChangedFrom } from './screenshots/changes.mjs'
import { compareWithFile, percent } from './screenshots/compare.mjs'

const FRONTEND = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const BACKEND = resolve(FRONTEND, '../backend')
const RENDERED = resolve(BACKEND, 'build/emails')
const OUT = resolve(FRONTEND, '../docs/design/emails')
const TABLE = resolve(OUT, 'before-after.md')

const SIZES = {
  desktop: { viewport: { width: 800, height: 600 }, deviceScaleFactor: 2 },
  // Not isMobile: the emails have no viewport meta tag, so a mobile browser would lay them out 980 px wide
  // and shrink them, where mail apps fit them to the screen.
  phone: { viewport: { width: 375, height: 812 }, deviceScaleFactor: 2 },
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

function fail(message) {
  console.error(message)
  process.exit(1)
}

async function main() {
  if (!args['no-render']) {
    console.log('Rendering the emails (./gradlew renderEmails)...')
    execFileSync('./gradlew', ['renderEmails', '--quiet'], { cwd: BACKEND, stdio: 'inherit' })
  }
  const samples = (await readdir(RENDERED).catch(() => []))
    .filter((f) => f.endsWith('.html') && f !== 'index.html')
    .map((f) => f.slice(0, -'.html'.length))
    .sort()
  if (!samples.length) fail(`No emails in ${RENDERED}. Run without --no-render.`)
  const named = args.emails?.split(',')
  const unknown = named?.filter((n) => !samples.includes(n)) ?? []
  if (unknown.length) fail(`Unknown email: ${unknown.join(', ')}. Emails: ${samples.join(', ')}`)

  await mkdir(OUT, { recursive: true })
  await removeStale(samples)
  const browser = await chromium.launch()
  const results = []
  try {
    for (const name of named ?? samples) {
      for (const size of sizes) results.push(await shoot(browser, name, size))
    }
  } finally {
    await browser.close()
  }
  const count = (...statuses) => results.filter((r) => statuses.includes(r.status)).length
  console.log(
    `\n${results.length} screenshots: ${count('changed', 'resized')} changed, ${count('new')} new, ` +
      `${count('unchanged')} unchanged`,
  )
  await writeBeforeAfter()
}

/** Deletes the images of samples that are no longer rendered. */
async function removeStale(samples) {
  for (const file of await readdir(OUT)) {
    const match = file.match(/^(.+)-(desktop|phone)\.png$/)
    if (match && !samples.includes(match[1])) {
      await rm(resolve(OUT, file))
      console.log(`  ${file.padEnd(30)} removed (no such email now)`)
    }
  }
}

async function shoot(browser, name, size) {
  const context = await browser.newContext({ ...SIZES[size], locale: 'en-GB', timezoneId: 'Europe/London' })
  const page = await context.newPage()
  await page.goto(pathToFileURL(resolve(RENDERED, `${name}.html`)).href)
  await page.evaluate(() => document.fonts.ready)
  const buffer = await page.screenshot({ fullPage: true })
  await context.close()
  const file = `${name}-${size}.png`
  const result = await compareWithFile(resolve(OUT, file), buffer)
  if (result.status !== 'unchanged') await writeFile(resolve(OUT, file), buffer)
  console.log(`  ${file.padEnd(30)} ${describe(result)}`)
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

async function writeBeforeAfter() {
  let images = []
  try {
    images = imagesChangedFrom(OUT, base)
  } catch (e) {
    console.log(`Can't compare with ${base}: ${e instanceof Error ? e.message : e}`)
  }
  if (!images.length) {
    await rm(TABLE, { force: true })
    console.log(`No images differ from ${base}, so there is no before-after.md.`)
    return
  }
  await writeFile(TABLE, beforeAfterTable(OUT, images, base))
  console.log(`Wrote docs/design/emails/before-after.md: ${images.length} image(s) that differ from ${base}.`)
  console.log('Commit and push them, then paste the table into the PR description.')
}

await main().catch((e) => {
  console.error(`\nEmail screenshots failed: ${e instanceof Error ? e.message : e}`)
  process.exitCode = 1
})
