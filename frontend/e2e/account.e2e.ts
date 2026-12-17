import { expect, test } from '@playwright/test'

/** Emails already sent link to /account#email. */
test('/account#email lands on the Emails section of Settings', async ({ page }) => {
  await page.goto('/account#email')
  await expect(page).toHaveURL(/\/settings#email$/)
  await expect(page.getByRole('region', { name: 'Emails' })).toBeVisible()
})

/** The e2e stack has no SMTP, so the email section explains how to set it up. */
test('the email section says email is not set up', async ({ page }) => {
  await page.goto('/settings')
  const section = page.getByRole('region', { name: 'Emails' })
  await expect(section.getByRole('note')).toContainText('Email isn’t set up')
  await expect(section.getByLabel('Send to')).toBeDisabled()
  await expect(section.getByLabel('Weekly round-up')).toBeDisabled()
  await expect(section.getByRole('button', { name: 'Send test email' })).toBeDisabled()
})

/** Preview needs no SMTP, only a snapshot: the e2e database has none, so it says so. */
test('the email previews explain when there is nothing to show yet', async ({ page }) => {
  await page.goto('/settings')
  const section = page.getByRole('region', { name: 'Emails' })
  await section.getByRole('button', { name: 'Preview' }).click()
  await expect(section.getByRole('alert')).toContainText('There are no portfolio snapshots yet')

  await section.getByLabel('Which email').selectOption('MONTHLY')
  await section.getByRole('button', { name: 'Preview' }).click()
  await expect(section.getByRole('alert')).toContainText('There are no portfolio snapshots yet')
})

test('the Status page shows the emails are off, and that no bank holidays are known yet', async ({ page }) => {
  await page.goto('/status')
  const panel = page.getByRole('region', { name: 'Emails' })
  await expect(panel.getByText('Off (not configured)')).toHaveCount(4)
  await expect(panel).toContainText('none known yet, so only weekends are skipped')
})
