import { expect, test } from '@playwright/test'
import { E2E_DEFAULT_PASSWORD, E2E_PASSWORD, E2E_USERNAME } from './stack'

/** Runs last: signing out ends the session the other tests share. */
test('sign out, then only the permanent password signs back in', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: 'Account menu' }).click()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByRole('button', { name: 'Sign in' })).toBeVisible()

  await page.getByLabel('Username').fill(E2E_USERNAME)
  await page.getByLabel('Password').fill(E2E_DEFAULT_PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toHaveText('Wrong username or password.')

  await page.getByLabel('Password').fill(E2E_PASSWORD)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Holdings' })).toBeVisible()
})
