import type { Portfolio } from './types'

const CACHE_KEY = 'newstracker.portfolio.v1'

export function readPortfolioCache(): Portfolio | undefined {
  try {
    const stored = sessionStorage.getItem(CACHE_KEY)
    if (!stored) return undefined
    const value: unknown = JSON.parse(stored)
    if (
      typeof value !== 'object' || value === null ||
      !Array.isArray((value as Portfolio).holdings) ||
      typeof (value as Portfolio).totals !== 'object' || (value as Portfolio).totals === null
    ) {
      sessionStorage.removeItem(CACHE_KEY)
      return undefined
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
  } catch {
    // Browser storage may be unavailable.
  }
}