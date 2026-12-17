import { expect, test } from '@playwright/test'

/**
 * The app sends a strict Content-Security-Policy (script-src 'self', style-src 'self', no inline code).
 * Anything the built app does that breaks it shows up as a violation here.
 */
test('every page loads without Content-Security-Policy violations', async ({ page }) => {
  const violations: string[] = []
  page.on('console', (message) => {
    if (message.text().includes('Content Security Policy')) violations.push(message.text())
  })
  await page.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (e) => {
      console.error(`Content Security Policy violation: ${e.violatedDirective} ${e.blockedURI}`)
    })
  })

  const response = await page.goto('/')
  expect(response?.headers()['content-security-policy']).toContain("script-src 'self'")
  await expect(page.getByLabel('Latest news')).toBeVisible()

  // Not 'networkidle': the live-ticker stream keeps a request open on every page.
  for (const path of [
    '/watchlist',
    '/performance',
    '/dividends',
    '/company/VOD.L',
    '/account',
    '/settings',
    '/status',
  ]) {
    await page.goto(path)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await expect(page.getByText('Page not found.')).toHaveCount(0)
  }
  // Give late renders (charts, logos) a moment to report.
  await page.waitForTimeout(1000)

  expect(violations).toEqual([])
})
