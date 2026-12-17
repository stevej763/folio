import { expect, test } from '@playwright/test'

test('status page lists every source; ones without keys are off', async ({ page }) => {
  await page.goto('/status')
  for (const name of ['yahoo-rss', 'google-news', 'uk-feeds', 'fca-rns', 'sec']) {
    await expect(page.getByRole('row').filter({ hasText: name })).toBeVisible()
  }
  for (const name of ['companies-house', 'marketaux', 'guardian', 'finnhub']) {
    await expect(page.getByRole('row').filter({ hasText: name })).toContainText('Off (not configured)')
  }
  await expect(page.getByText('No source is currently failing.')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Stored data' })).toBeVisible()
})

test('settings lists the blocked publishers', async ({ page }) => {
  await page.goto('/settings')
  await expect(page.locator('.blocked-publishers')).toContainText('StockInvest.us')
})

test('watchlist shows both markets and saves an edit', async ({ page }) => {
  await page.goto('/watchlist')
  const vod = page.getByRole('row').filter({ has: page.getByRole('link', { name: 'VOD.L' }) })
  await expect(vod).toContainText('London')
  await expect(vod).toContainText('98.40p')
  await expect(page.getByRole('row').filter({ has: page.getByRole('link', { name: 'AAPL' }) })).toContainText(
    'Watching',
  )

  await vod.getByRole('button', { name: 'Edit' }).click()
  await vod.getByRole('spinbutton').first().fill('1500')
  await vod.getByRole('button', { name: 'Save' }).click()
  await expect(vod).toContainText('1,500')
})

test('watchlist filters narrow the rows and are kept in the URL', async ({ page }) => {
  await page.goto('/watchlist')
  const vodLink = page.getByRole('link', { name: 'VOD.L' })
  const aaplLink = page.getByRole('link', { name: 'AAPL' })
  await expect(aaplLink).toBeVisible()

  await page.getByRole('combobox', { name: 'Filter watchlist by market' }).selectOption('UK')
  await expect(aaplLink).toBeHidden()
  await expect(vodLink).toBeVisible()
  await expect(page).toHaveURL(/market=uk/)

  // Survives a reload.
  await page.reload()
  await expect(vodLink).toBeVisible()
  await expect(aaplLink).toBeHidden()

  // Neither seeded company is an ETF or fund.
  await page.getByRole('radio', { name: 'ETFs & funds' }).click()
  await expect(page.getByRole('radio', { name: 'ETFs & funds' })).toBeChecked()
  await expect(page.getByText('Nothing matches these filters.')).toBeVisible()

  await page.getByRole('button', { name: 'Clear filters' }).click()
  await page.getByRole('searchbox', { name: 'Search watchlist' }).fill('apple')
  await expect(aaplLink).toBeVisible()
  await expect(vodLink).toBeHidden()
})
