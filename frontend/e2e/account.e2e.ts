import { expect, test } from '@playwright/test'

/** The e2e stack has no SMTP, so the daily email section explains how to set it up. */
test('the daily email section says email is not set up', async ({ page }) => {
  await page.goto('/account')
  const section = page.getByRole('region', { name: 'Daily email' })
  await expect(section.getByRole('note')).toContainText('Email isn’t set up')
  await expect(section.getByLabel('Send to')).toBeDisabled()
  await expect(section.getByRole('button', { name: 'Send test email' })).toBeDisabled()
})
