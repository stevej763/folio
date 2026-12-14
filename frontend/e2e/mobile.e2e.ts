import { expect, test } from '@playwright/test'

/**
 * Phone layout guards (iPhone-sized viewport, touch). The page must never be wider than the screen:
 * on iPhone that lets the whole page pan sideways. html/body clip horizontal overflow as a safety net,
 * so the check lifts that clip first to see what would leak.
 */
const ROUTES = ['/', '/watchlist', '/performance', '/dividends', '/company/VOD.L', '/account', '/status']

for (const route of ROUTES) {
  test(`${route} fits the phone screen`, async ({ page }) => {
    await page.goto(route)
    await expect(page.locator('main .page, main .dashboard').first()).toBeVisible()
    await expect(page.locator('.state-loading, [aria-busy="true"]')).toHaveCount(0)
    const { clientWidth, scrollWidth } = await page.evaluate(() => {
      document.documentElement.style.overflowX = 'visible'
      document.body.style.overflowX = 'visible'
      return { clientWidth: document.documentElement.clientWidth, scrollWidth: document.documentElement.scrollWidth }
    })
    expect(scrollWidth).toBeLessThanOrEqual(clientWidth)
  })
}

test('text fields are 16px on touch screens, so iOS does not zoom in on focus', async ({ page }) => {
  await page.goto('/watchlist')
  // The add-company search and the table filter's search (in the panel behind the Filter button).
  await page.getByRole('button', { name: /^Filter and search watchlist/ }).click()
  const boxes = page.getByRole('searchbox')
  await expect(boxes).toHaveCount(2)
  for (const box of await boxes.all()) {
    expect(await box.evaluate((el) => getComputedStyle(el).fontSize)).toBe('16px')
  }
})

test('the tab bar shows five items, each at least 44 × 44', async ({ page }) => {
  await page.goto('/')
  const tabBar = page.locator('.tab-bar')
  await expect(tabBar).toBeVisible()
  const items = tabBar.locator(':scope > a, :scope > button')
  await expect(items).toHaveCount(5)
  await expect(items).toHaveText(['Dashboard', 'Watchlist', 'Performance', 'Dividends', 'More'])
  for (const item of await items.all()) {
    const box = (await item.boundingBox())!
    expect(box.width).toBeGreaterThanOrEqual(44)
    expect(box.height).toBeGreaterThanOrEqual(44)
  }
  await expect(tabBar.getByRole('link', { name: 'Dashboard' })).toHaveAttribute('aria-current', 'page')
})

test('the header nav is hidden on phones', async ({ page }) => {
  await page.goto('/')
  await expect(page.locator('.tab-bar')).toBeVisible()
  await expect(page.locator('.app-nav')).toBeHidden()
})

test('More opens a sheet with Sign out, and Escape closes it', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: 'More', exact: true }).click()
  const sheet = page.getByRole('dialog', { name: 'More' })
  await expect(sheet).toBeVisible()
  await expect(sheet.getByRole('button', { name: 'Sign out' })).toBeVisible()
  await expect(sheet.getByRole('link', { name: /^Status/ })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(sheet).toBeHidden()
})

test('the Latest tab shows the feed and hides the holdings', async ({ page }) => {
  await page.goto('/')
  await expect(page.locator('.holdings-list')).toBeVisible()
  await page.getByRole('tab', { name: 'Latest' }).click()
  await expect(page).toHaveURL(/view=latest/)
  await expect(page.locator('.feed-item').first()).toBeVisible()
  await expect(page.locator('.panel-holdings')).toBeHidden()
})
