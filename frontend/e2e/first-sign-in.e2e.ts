import { expect, test } from '@playwright/test'
import { E2E_DEFAULT_PASSWORD, E2E_PASSWORD, E2E_USERNAME } from './stack'

/**
 * First start: no permanent password is stored. The .env credentials only get past the login screen,
 * to set one. Saves the signed-in session for the other tests.
 */
test('first sign-in: wrong details are refused, default details lead to setting the permanent password', async ({
  page,
}) => {
  await page.goto('/')
  await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible()

  await page.getByLabel('Username').fill(E2E_USERNAME)
  await page.getByLabel('Password').fill('not-the-password')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toHaveText('Wrong username or password.')

  await page.getByLabel('Password').fill(E2E_DEFAULT_PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Choose your password' })).toBeVisible()

  // Weak choices are rejected by the server, and the message is shown.
  await page.getByLabel('Default password').fill(E2E_DEFAULT_PASSWORD)
  await page.getByLabel(/^New password/).fill(E2E_DEFAULT_PASSWORD)
  await page.getByLabel('Repeat new password').fill(E2E_DEFAULT_PASSWORD)
  await page.getByRole('button', { name: 'Save password' }).click()
  await expect(page.getByRole('alert')).toContainText('default password')

  await page.getByLabel(/^New password/).fill(E2E_PASSWORD)
  await page.getByLabel('Repeat new password').fill(E2E_PASSWORD)
  await page.getByRole('button', { name: 'Save password' }).click()

  // Straight into the app, without signing in again.
  await expect(page.getByRole('heading', { name: 'Holdings' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Account menu' })).toContainText(E2E_USERNAME)

  await page.context().storageState({ path: 'e2e/.auth/session.json' })
})
