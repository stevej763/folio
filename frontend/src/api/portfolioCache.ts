import type { Portfolio } from './types'

const CACHE_KEY = 'folio.portfolio.v1'
const LEGACY_CACHE_KEY = 'newstracker.portfolio.v1'

export function readPortfolioCache(): Portfolio | undefined {
  try {
    const current = sessionStorage.getItem(CACHE_KEY)
    const legacy = current === null ? sessionStorage.getItem(LEGACY_CACHE_KEY) : null
    const stored = current ?? legacy
    if (!stored) return undefined
    const value: unknown = JSON.parse(stored)
    if (
      typeof value !== 'object' || value === null ||
      !Array.isArray((value as Portfolio).holdings) ||
      typeof (value as Portfolio).totals !== 'object' || (value as Portfolio).totals === null
    ) {
      sessionStorage.removeItem(CACHE_KEY)
      sessionStorage.removeItem(LEGACY_CACHE_KEY)
      return undefined
    }
    if (legacy !== null) {
      try {
        sessionStorage.setItem(CACHE_KEY, legacy)
        sessionStorage.removeItem(LEGACY_CACHE_KEY)
      } catch {
        // Keep serving the cached portfolio if migrating browser storage fails.
      }
    }
    return value as Portfolio
  } catch {
    return undefined
  }
}

export function writePortfolioCache(portfolio: Portfolio): void {
  try {
    sessionStorage.setItem(CACHE_KEY, JSON.stringify(portfolio))
  } catch {
    // The in-memory query cache remains available if browser storage is disabled or full.
  }
}

export function clearPortfolioCache(): void {
  try {
    sessionStorage.removeItem(CACHE_KEY)
    sessionStorage.removeItem(LEGACY_CACHE_KEY)
  } catch {
    // Browser storage may be unavailable.
  }
}