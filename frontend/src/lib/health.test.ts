import { describe, expect, it } from 'vitest'
import type { BrokerAccountStatus, EmailSettings, IngestStatus, ProviderInfo, Trading212Status } from '../api/types'
import { emailState, providerState, summariseHealth } from './health'

const run = (failures: number) => ({
  provider: 'p',
  startedAt: '2026-12-14T08:00:00Z',
  finishedAt: '2026-12-14T08:01:00Z',
  targets: 1,
  fetched: 1,
  created: 0,
  duplicates: 0,
  irrelevant: 0,
  blocked: 0,
  failures,
})

function provider(name: string, overrides: Partial<ProviderInfo> = {}): ProviderInfo {
  return { name, kind: 'COMPANY_NEWS', enabled: true, pausedUntil: null, lastRun: run(0), ...overrides }
}

function ingest(...providers: ProviderInfo[]): IngestStatus {
  return { providers, cursors: [] }
}

function account(lastError: string | null = null): BrokerAccountStatus {
  const history = { lastSyncedAt: null, lastError: null, count: 0 }
  return {
    account: 'ISA',
    lastSyncedAt: '2026-12-14T08:00:00Z',
    lastAttemptAt: '2026-12-14T08:00:00Z',
    lastError,
    positions: 1,
    figures: null,
    orders: history,
    dividends: history,
    transactions: history,
  }
}

function broker(...accounts: BrokerAccountStatus[]): Trading212Status {
  return { configured: true, running: false, accounts, unmapped: [] }
}

describe('providerState', () => {
  it('labels each state as the Status page shows it', () => {
    expect(providerState(provider('a', { enabled: false }))).toEqual({ key: 'off', label: 'Off (not configured)' })
    expect(providerState(provider('a', { pausedUntil: '2026-12-14T09:30:00Z' }))).toEqual({
      key: 'paused',
      label: 'Paused until 14 Dec, 09:30 (rate limited)',
    })
    expect(providerState(provider('a', { lastRun: run(2) }))).toEqual({ key: 'errors', label: 'Errors' })
    expect(providerState(provider('a'))).toEqual({ key: 'ok', label: 'OK' })
    expect(providerState(provider('a', { lastRun: null }))).toEqual({ key: 'waiting', label: 'Waiting for first run' })
  })
})

describe('summariseHealth', () => {
  it('is ok when every source is fine, off or waiting', () => {
    const status = ingest(provider('a'), provider('b', { enabled: false }), provider('c', { lastRun: null }))
    expect(summariseHealth(status, broker(account()))).toEqual({ level: 'ok', count: 0 })
  })

  it('warns about a paused provider', () => {
    const status = ingest(provider('a'), provider('b', { pausedUntil: '2026-12-14T09:30:00Z' }))
    expect(summariseHealth(status, broker(account()))).toEqual({ level: 'warning', count: 1 })
  })

  it('reports an erroring provider as an error, counting warnings too', () => {
    const status = ingest(provider('a', { lastRun: run(3) }), provider('b', { pausedUntil: '2026-12-14T09:30:00Z' }))
    expect(summariseHealth(status, broker(account()))).toEqual({ level: 'error', count: 2 })
  })

  it('ignores failures on a provider that is switched off', () => {
    const status = ingest(provider('a', { enabled: false, lastRun: run(3) }))
    expect(summariseHealth(status, broker())).toEqual({ level: 'ok', count: 0 })
  })

  it('reports a broker account whose last sync failed', () => {
    expect(summariseHealth(ingest(provider('a')), broker(account('HTTP 401'), account()))).toEqual({
      level: 'error',
      count: 1,
    })
  })

  it('is unknown until both are loaded', () => {
    expect(summariseHealth(undefined, broker())).toEqual({ level: 'unknown', count: 0 })
    expect(summariseHealth(ingest(), undefined)).toEqual({ level: 'unknown', count: 0 })
  })
})

function email(overrides: Partial<EmailSettings> = {}): EmailSettings {
  return {
    enabled: true,
    recipient: 'me@example.com',
    sendTime: '07:30',
    mailConfigured: true,
    from: 'folio@example.com',
    lastSentOn: '2026-12-11',
    lastAttemptAt: null,
    lastError: null,
    roundups: [],
    whatHappened: false,
    aiAvailable: true,
    ...overrides,
  }
}

describe('the round-ups', () => {
  const weekly = { kind: 'WEEKLY' as const, enabled: true, lastSentOn: null, lastAttemptAt: null, lastError: 'nope' }

  it('each has its own state', () => {
    expect(emailState(email(), weekly)).toEqual({ key: 'errors', label: 'Failing' })
    expect(emailState(email(), { ...weekly, enabled: false })).toEqual({ key: 'off', label: 'Off' })
  })

  it('a failing round-up counts as one error with the daily email', () => {
    expect(summariseHealth(ingest(provider('a')), broker(), email({ lastError: 'x', roundups: [weekly] }))).toEqual({
      level: 'error',
      count: 1,
    })
  })
})

describe('the daily email', () => {
  it('has a state like a source', () => {
    expect(emailState(email())).toEqual({ key: 'ok', label: 'OK' })
    expect(emailState(email({ lastError: 'nope' }))).toEqual({ key: 'errors', label: 'Failing' })
    expect(emailState(email({ lastSentOn: null }))).toEqual({ key: 'waiting', label: 'Waiting for first send' })
    expect(emailState(email({ enabled: false, lastError: 'nope' }))).toEqual({ key: 'off', label: 'Off' })
    expect(emailState(email({ mailConfigured: false }))).toEqual({ key: 'off', label: 'Off (not configured)' })
  })

  it('counts as an error while its last send failed', () => {
    expect(summariseHealth(ingest(provider('a')), broker(), email({ lastError: 'nope' }))).toEqual({
      level: 'error',
      count: 1,
    })
    expect(summariseHealth(ingest(provider('a')), broker(), email({ enabled: false, lastError: 'nope' }))).toEqual({
      level: 'ok',
      count: 0,
    })
    expect(summariseHealth(ingest(provider('a')), broker(), undefined)).toEqual({ level: 'ok', count: 0 })
  })
})
