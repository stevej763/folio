import type { IngestStatus, ProviderInfo, Trading212Status } from '../api/types'
import { formatLondonTime } from './format'

export type ProviderStateKey = 'off' | 'paused' | 'errors' | 'ok' | 'waiting'

/** One news or filings source's state, as the Status page shows it. */
export function providerState(p: ProviderInfo): { key: ProviderStateKey; label: string } {
  if (!p.enabled) return { key: 'off', label: 'Off (not configured)' }
  if (p.pausedUntil) return { key: 'paused', label: `Paused until ${formatLondonTime(p.pausedUntil)} (rate limited)` }
  if (p.lastRun && p.lastRun.failures > 0) return { key: 'errors', label: 'Errors' }
  if (p.lastRun) return { key: 'ok', label: 'OK' }
  return { key: 'waiting', label: 'Waiting for first run' }
}

export type HealthLevel = 'ok' | 'warning' | 'error' | 'unknown'

export interface HealthSummary {
  level: HealthLevel
  /** Sources counted as errors or warnings. */
  count: number
}

/**
 * Whether any source needs attention: an enabled provider whose last run failed, or a broker account
 * whose last sync failed, is an error; a paused (rate-limited) provider is a warning. Each source is
 * counted once, in the same state the Status page shows for it. Unknown until both are loaded.
 */
export function summariseHealth(ingest?: IngestStatus, broker?: Trading212Status): HealthSummary {
  if (!ingest || !broker) return { level: 'unknown', count: 0 }
  let errors = 0
  let warnings = 0
  for (const p of ingest.providers) {
    const { key } = providerState(p)
    if (key === 'errors') errors++
    else if (key === 'paused') warnings++
  }
  for (const a of broker.accounts ?? []) {
    if (a.lastError) errors++
  }
  const level = errors > 0 ? 'error' : warnings > 0 ? 'warning' : 'ok'
  return { level, count: errors + warnings }
}
