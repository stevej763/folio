import { expect, test } from '@playwright/test'

/**
 * Phone layout guards (iPhone-sized viewport, touch). The page must never be wider than the screen:
 * on iPhone that lets the whole page pan sideways. html/body clip horizontal overflow as a safety net,
 * so the check lifts that clip first to see what would leak.
 */
const ROUTES = ['/', '/watchlist', '/dividends', '/company/VOD.L', '/account', '/status']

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
