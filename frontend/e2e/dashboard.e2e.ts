import { expect, test } from '@playwright/test'

test.describe('dashboard', () => {
  test('ticker shows the latest relevant items and connects for live updates', async ({ page }) => {
    await page.goto('/')
    const ticker = page.getByLabel('Latest news')
    await expect(ticker.getByRole('link', { name: 'Vodafone completes tower sale' })).toBeVisible()
    await expect(ticker.getByRole('link', { name: 'Q3 Trading Update' })).toBeVisible()
    // The routine buyback notice stays off the ticker.
    await expect(ticker.getByRole('link', { name: 'Transaction in Own Shares' })).toHaveCount(0)
    // The server-sent events stream is connected (through the same session as the page).
    await expect(page.getByTitle('Live updates on')).toBeVisible()
  })

  test('holdings list the owned London share and its cost in pounds', async ({ page }) => {
    await page.goto('/')
    const row = page.getByRole('row').filter({ has: page.getByRole('link', { name: 'VOD.L' }) })
    await expect(row).toContainText('1,000')
    await expect(page.getByRole('row').filter({ hasText: 'AAPL' })).toHaveCount(0)
  })

  test('feed merges news and RNS, hides routine filings until asked, and filters by market', async ({ page }) => {
    await page.goto('/')
    const feed = page.locator('.feed')
    await expect(feed.getByRole('link', { name: 'Vodafone completes tower sale' })).toBeVisible()
    await expect(feed.getByRole('link', { name: 'Q3 Trading Update' })).toBeVisible()
    await expect(feed.getByRole('link', { name: 'Apple unveils new chip' })).toBeVisible()
    await expect(feed.getByRole('link', { name: 'Transaction in Own Shares' })).toHaveCount(0)

    await page.getByRole('button', { name: 'Filters' }).click()
    await page.getByLabel('Show routine filings').check()
    await expect(feed.getByRole('link', { name: 'Transaction in Own Shares' })).toBeVisible()

    await page.getByLabel('Market', { exact: true }).selectOption({ label: 'London only' })
    await expect(feed.getByRole('link', { name: 'Apple unveils new chip' })).toHaveCount(0)
    await expect(feed.getByRole('link', { name: 'Vodafone completes tower sale' })).toBeVisible()
  })

  test('company page deep link survives a reload and shows registry links and RNS', async ({ page }) => {
    await page.goto('/company/VOD.L')
    await page.reload()
    await expect(page.getByRole('heading', { name: /Vodafone Group Public Limited Company/ })).toBeVisible()
    await expect(page.getByRole('link', { name: '213800TB53ELEUKM7Q61' })).toHaveAttribute('href', /gleif/)
    await expect(page.getByRole('link', { name: '01833679' })).toHaveAttribute('href', /company-information/)
    await expect(page.getByRole('link', { name: 'Q3 Trading Update' })).toBeVisible()
  })
})
