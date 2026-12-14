import { expect, test } from '@playwright/test'

test.describe('keeping articles and blocking publishers', () => {
  test('keep an article, then find it with "Kept only"', async ({ page }) => {
    await page.goto('/')
    const item = page.locator('.feed-item').filter({ hasText: 'Vodafone completes tower sale' })
    await item.getByRole('button', { name: 'Keep' }).click()
    await expect(item.getByRole('button', { name: 'Kept' })).toBeVisible()

    await page.getByRole('button', { name: 'Filters' }).click()
    await page.getByLabel('Kept only').check()
    const feed = page.locator('.feed')
    await expect(feed.getByRole('link', { name: 'Vodafone completes tower sale' })).toBeVisible()
    await expect(feed.getByRole('link', { name: 'Apple unveils new chip' })).toHaveCount(0)
  })

  test('block a publisher from the feed, see it on the status page, then unblock it', async ({ page }) => {
    await page.goto('/')
    const feed = page.locator('.feed')
    const item = page.locator('.feed-item').filter({ hasText: 'Vodafone shares climb after broker upgrade' })
    page.once('dialog', (dialog) => dialog.accept())
    await item.getByRole('button', { name: 'Block Wisevoter' }).click()
    await expect(feed.getByRole('link', { name: 'Vodafone shares climb after broker upgrade' })).toHaveCount(0)

    await page.getByRole('link', { name: 'Status' }).click()
    const blocked = page.locator('.blocked-publishers li').filter({ hasText: 'Wisevoter' })
    await expect(blocked).toBeVisible()
    await blocked.getByRole('button', { name: 'Unblock' }).click()
    await expect(blocked).toHaveCount(0)

    await page.getByRole('link', { name: 'Dashboard' }).click()
    await expect(feed.getByRole('link', { name: 'Vodafone shares climb after broker upgrade' })).toBeVisible()
  })
})
