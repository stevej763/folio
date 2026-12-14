import { expect, test } from '@playwright/test'

/** The e2e stack has no SMTP, so the daily email section explains how to set it up. */
test('the daily email section says email is not set up', async ({ page }) => {
  await page.goto('/account')
  const section = page.getByRole('region', { name: 'Daily email' })
  await expect(section.getByRole('note')).toContainText('Email isn’t set up')
  await expect(section.getByLabel('Send to')).toBeDisabled()
  await expect(section.getByRole('button', { name: 'Send test email' })).toBeDisabled()
})

/** Preview needs no SMTP, only a snapshot: the e2e database has none, so it says so. */
test('the daily email preview explains when there is nothing to show yet', async ({ page }) => {
  await page.goto('/account')
  const section = page.getByRole('region', { name: 'Daily email' })
  await section.getByRole('button', { name: 'Preview' }).click()
  await expect(section.getByRole('alert')).toContainText('There are no portfolio snapshots yet')
})

test('the Status page shows the daily email is off, and that no bank holidays are known yet', async ({ page }) => {
  await page.goto('/status')
  const panel = page.getByRole('region', { name: 'Daily email' })
  await expect(panel.getByText('Off (not configured)')).toBeVisible()
  await expect(panel).toContainText('none known yet, so only weekends are skipped')
})
