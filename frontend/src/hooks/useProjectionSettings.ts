import { useSyncExternalStore } from 'react'

export type ProjectionMode = 'scenario' | 'montecarlo'

/** Projection assumptions, kept in this browser. Rates are annual percentages. */
export interface ProjectionSettings {
  mode: ProjectionMode
  low: number
  expected: number
  high: number
  /** Monte Carlo: annual volatility, %. */
  volatility: number
  /** Monte Carlo: how many random paths. */
  runs: number
  years: number
  /** Paid in each month, £; null means use the average of the last 12 months. */
  monthly: number | null
  inflation: number
  real: boolean
  reinvestDividends: boolean
}

export const PROJECTION_KEY = 'folio-projection'

export const DEFAULT_PROJECTION: ProjectionSettings = {
  mode: 'scenario',
  low: 4,
  expected: 7,
  high: 10,
  volatility: 15,
  runs: 2_000,
  years: 20,
  monthly: null,
  inflation: 2.5,
  real: true,
  reinvestDividends: true,
}

const listeners = new Set<() => void>()
let current: ProjectionSettings | null = null

function read(): ProjectionSettings {
  try {
    const stored = JSON.parse(localStorage.getItem(PROJECTION_KEY) ?? 'null') as Partial<ProjectionSettings> | null
    if (!stored || typeof stored !== 'object') return DEFAULT_PROJECTION
    // Keep only known keys of the right type, so an old or hand-edited value can't break the page.
    const merged = { ...DEFAULT_PROJECTION }
    for (const key of Object.keys(DEFAULT_PROJECTION) as (keyof ProjectionSettings)[]) {
      if (typeof stored[key] === typeof DEFAULT_PROJECTION[key]) (merged as Record<string, unknown>)[key] = stored[key]
    }
    merged.monthly = typeof stored.monthly === 'number' && Number.isFinite(stored.monthly) ? stored.monthly : null
    if (merged.mode !== 'scenario' && merged.mode !== 'montecarlo') merged.mode = 'scenario'
    return merged
  } catch {
    return DEFAULT_PROJECTION
  }
}

export function setProjectionSettings(change: Partial<ProjectionSettings> | null) {
  const next = change === null ? DEFAULT_PROJECTION : { ...snapshot(), ...change }
  try {
    if (change === null) localStorage.removeItem(PROJECTION_KEY)
    else localStorage.setItem(PROJECTION_KEY, JSON.stringify(next))
  } catch {
    // Storage unavailable: the change still applies until the page reloads.
  }
  current = next
  listeners.forEach((listener) => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

function snapshot(): ProjectionSettings {
  if (current === null) current = read()
  return current
}

/** Projection settings shared by the Account page and the Performance page. Pass null to reset. */
export function useProjectionSettings(): [ProjectionSettings, (change: Partial<ProjectionSettings> | null) => void] {
  return [useSyncExternalStore(subscribe, snapshot, () => DEFAULT_PROJECTION), setProjectionSettings]
}
