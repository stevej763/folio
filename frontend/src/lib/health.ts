import type { EmailSettings, IngestStatus, ProviderInfo, Trading212Status } from '../api/types'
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

/** The daily email's state for the Status page: failing only while it's switched on and the last send failed. */
export function emailState(e: EmailSettings): { key: ProviderStateKey; label: string } {
  if (!e.mailConfigured) return { key: 'off', label: 'Off (not configured)' }
  if (!e.enabled) return { key: 'off', label: 'Off' }
  if (e.lastError) return { key: 'errors', label: 'Failing' }
  if (e.lastSentOn) return { key: 'ok', label: 'OK' }
  return { key: 'waiting', label: 'Waiting for first send' }
}

export type HealthLevel = 'ok' | 'warning' | 'error' | 'unknown'

export interface HealthSummary {
  level: HealthLevel
  /** Sources counted as errors or warnings. */
  count: number
}

/**
 * Whether anything needs attention: an enabled provider whose last run failed, a broker account whose
 * last sync failed, or a daily email whose last send failed, is an error; a paused (rate-limited) provider
 * is a warning. Each is counted once, in the same state the Status page shows for it. Unknown until the
 * sources are loaded; the email counts once it is.
 */
export function summariseHealth(ingest?: IngestStatus, broker?: Trading212Status, email?: EmailSettings): HealthSummary {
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
  if (email && emailState(email).key === 'errors') errors++
  const level = errors > 0 ? 'error' : warnings > 0 ? 'warning' : 'ok'
  return { level, count: errors + warnings }
}
