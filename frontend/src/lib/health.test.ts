import { describe, expect, it } from 'vitest'
import type { BrokerAccountStatus, EmailSettings, IngestStatus, ProviderInfo, Trading212Status } from '../api/types'
import type { BankHolidayStatus, SnapshotStatus, SummaryStatus, TriageStatus } from '../api/types'
import { aiChip, attentionItems, emailChip, emailState, providerState, resumesAt, summariseHealth } from './health'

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
  return {
    name,
    kind: 'COMPANY_NEWS',
    enabled: true,
    pausedUntil: null,
    lastRun: run(0),
    ...overrides,
  }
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
    expect(providerState(provider('a', { enabled: false }))).toEqual({
      key: 'off',
      label: 'Off (not configured)',
    })
    expect(providerState(provider('a', { pausedUntil: '2026-12-14T09:30:00Z' }))).toEqual({
      key: 'limited',
      label: 'Rate limited',
    })
    expect(resumesAt(provider('a', { pausedUntil: '2026-12-14T09:30:00Z' }))).toBe('14 Dec, 09:30')
    expect(providerState(provider('a', { lastRun: run(2) }))).toEqual({
      key: 'errors',
      label: 'Errors',
    })
    expect(providerState(provider('a'))).toEqual({ key: 'ok', label: 'OK' })
    expect(providerState(provider('a', { lastRun: null }))).toEqual({
      key: 'waiting',
      label: 'Waiting for first run',
    })
  })
})

const ok = (...providers: ProviderInfo[]) => ({
  ingest: ingest(...providers),
  broker: broker(account()),
})
const paused = '2026-12-14T09:30:00Z'

function summaries(overrides: Partial<SummaryStatus> = {}): SummaryStatus {
  return {
    enabled: true,
    configured: true,
    model: 'm',
    pending: 0,
    done: 0,
    skipped: 0,
    failed: 0,
    lastError: null,
    pausedUntil: null,
    today: {
      filings: 0,
      filingCap: 200,
      inputTokens: 0,
      outputTokens: 0,
      tokenCap: 1000,
      estimatedCostUsd: 0,
    },
    ...overrides,
  }
}

function triage(overrides: Partial<TriageStatus> = {}): TriageStatus {
  return {
    enabled: true,
    configured: true,
    model: 'm',
    pending: 0,
    lastError: null,
    pausedUntil: null,
    today: {
      calls: 0,
      articles: 0,
      inputTokens: 0,
      outputTokens: 0,
      tokenCap: 1000,
      estimatedCostUsd: 0,
    },
    ...overrides,
  }
}

describe('summariseHealth', () => {
  it('is ok when every source is fine, off or waiting', () => {
    const status = ingest(provider('a'), provider('b', { enabled: false }), provider('c', { lastRun: null }))
    expect(summariseHealth({ ingest: status, broker: broker(account()) })).toEqual({ level: 'ok', count: 0 })
  })

  it('never counts a rate-limited provider', () => {
    expect(summariseHealth(ok(provider('a'), provider('b', { pausedUntil: paused })))).toEqual({
      level: 'ok',
      count: 0,
    })
  })

  it('reports an erroring provider as an error', () => {
    const input = ok(provider('a', { lastRun: run(3) }), provider('b', { pausedUntil: paused }))
    expect(summariseHealth(input)).toEqual({ level: 'error', count: 1 })
  })

  it('ignores failures on a provider that is switched off', () => {
    expect(
      summariseHealth({
        ingest: ingest(provider('a', { enabled: false, lastRun: run(3) })),
        broker: broker(),
      }),
    ).toEqual({
      level: 'ok',
      count: 0,
    })
  })

  it('reports a broker account whose last sync failed', () => {
    const input = {
      ingest: ingest(provider('a')),
      broker: broker(account('HTTP 401'), account()),
    }
    expect(summariseHealth(input)).toEqual({ level: 'error', count: 1 })
  })

  it('reports a broker order, dividend or deposit sync that failed', () => {
    const a = account()
    a.orders = { ...a.orders, lastError: 'HTTP 429' }
    expect(summariseHealth({ ingest: ingest(), broker: broker(a) })).toEqual({
      level: 'error',
      count: 1,
    })
  })

  it('warns when the AI is out of credit, and errors on another AI failure', () => {
    const base = ok(provider('a'))
    expect(
      summariseHealth({
        ...base,
        summaries: summaries({ pausedUntil: paused }),
      }),
    ).toEqual({
      level: 'warning',
      count: 1,
    })
    expect(summariseHealth({ ...base, triage: triage({ lastError: 'boom' }) })).toEqual({ level: 'error', count: 1 })
    // Switched off or without a key, it isn't a problem.
    expect(
      summariseHealth({
        ...base,
        summaries: summaries({ enabled: false, lastError: 'old' }),
      }).count,
    ).toBe(0)
    expect(
      summariseHealth({
        ...base,
        triage: triage({ configured: false, pausedUntil: paused }),
      }).count,
    ).toBe(0)
  })

  it('warns when the bank holiday sync failed', () => {
    const holidays: BankHolidayStatus = {
      known: 0,
      next: null,
      knownUntil: null,
      lastSync: { at: paused, saved: 0, error: 'HTTP 503' },
    }
    expect(summariseHealth({ ...ok(provider('a')), holidays })).toEqual({
      level: 'warning',
      count: 1,
    })
  })

  it('warns when the last snapshot skipped an account', () => {
    const snapshots: SnapshotStatus = {
      latest: '2026-12-14',
      days: 3,
      lastRun: {
        asOf: '2026-12-14',
        at: paused,
        saved: ['ISA'],
        skipped: ['Invest: no figures'],
      },
    }
    expect(summariseHealth({ ...ok(provider('a')), snapshots })).toEqual({
      level: 'warning',
      count: 1,
    })
  })

  it('is unknown until both are loaded', () => {
    expect(summariseHealth({ broker: broker() })).toEqual({
      level: 'unknown',
      count: 0,
    })
    expect(summariseHealth({ ingest: ingest() })).toEqual({
      level: 'unknown',
      count: 0,
    })
  })
})

describe('attentionItems', () => {
  it('lists errors before warnings, and says which companies are failing', () => {
    const snapshots: SnapshotStatus = {
      latest: null,
      days: 0,
      lastRun: { asOf: '2026-12-14', at: paused, saved: [], skipped: ['x'] },
    }
    const cursor = (symbol: string, lastSuccessAt: string | null) => ({
      provider: 'a',
      symbol,
      lastFetchedAt: null,
      lastSuccessAt,
      lastError: 'HTTP 500',
    })
    const items = attentionItems({
      ...ok(provider('a', { lastRun: run(2) })),
      ingest: {
        providers: [provider('a', { lastRun: run(2) })],
        cursors: [cursor('X', '2026-12-14T10:12:00Z'), cursor('Y', '2026-12-14T11:00:00Z')],
      },
      snapshots,
    })
    expect(items.map((i) => [i.id, i.level])).toEqual([
      ['source:a', 'error'],
      ['job:snapshot', 'warning'],
    ])
    expect(items[0]).toMatchObject({
      detail: '2 companies failing to fetch since 10:12.',
      action: { kind: 'run', provider: 'a' },
    })
  })

  it('falls back to a plain sentence when no company has an error', () => {
    const [item] = attentionItems(ok(provider('a', { lastRun: run(1) })))
    expect(item?.detail).toBe('The last run failed.')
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
  const weekly = {
    kind: 'WEEKLY' as const,
    enabled: true,
    lastSentOn: null,
    lastAttemptAt: null,
    lastError: 'nope',
  }

  it('each has its own state', () => {
    expect(emailState(email(), weekly)).toEqual({
      key: 'errors',
      label: 'Failing',
    })
    expect(emailState(email(), { ...weekly, enabled: false })).toEqual({
      key: 'off',
      label: 'Off',
    })
  })

  it('a failing round-up counts as an error of its own', () => {
    expect(
      summariseHealth({
        ingest: ingest(provider('a')),
        broker: broker(),
        email: email({ lastError: 'x', roundups: [weekly] }),
      }),
    ).toEqual({
      level: 'error',
      count: 2,
    })
  })
})

describe('the daily email', () => {
  it('has a state like a source', () => {
    expect(emailState(email())).toEqual({ key: 'ok', label: 'OK' })
    expect(emailState(email({ lastError: 'nope' }))).toEqual({
      key: 'errors',
      label: 'Failing',
    })
    expect(emailState(email({ lastSentOn: null }))).toEqual({
      key: 'waiting',
      label: 'Waiting for first send',
    })
    expect(emailState(email({ enabled: false, lastError: 'nope' }))).toEqual({
      key: 'off',
      label: 'Off',
    })
    expect(emailState(email({ mailConfigured: false }))).toEqual({
      key: 'off',
      label: 'Off (not configured)',
    })
  })

  it('counts as an error while its last send failed', () => {
    expect(
      summariseHealth({
        ingest: ingest(provider('a')),
        broker: broker(),
        email: email({ lastError: 'nope' }),
      }),
    ).toEqual({
      level: 'error',
      count: 1,
    })
    expect(
      summariseHealth({
        ingest: ingest(provider('a')),
        broker: broker(),
        email: email({ enabled: false, lastError: 'nope' }),
      }),
    ).toEqual({
      level: 'ok',
      count: 0,
    })
    expect(summariseHealth({ ingest: ingest(provider('a')), broker: broker() })).toEqual({ level: 'ok', count: 0 })
  })
})

describe('the Settings chips', () => {
  const weekly = { kind: 'WEEKLY' as const, enabled: true, lastSentOn: null, lastAttemptAt: null, lastError: 'nope' }

  it('says whether the emails are getting out', () => {
    expect(emailChip(email())).toEqual({ key: 'ok', label: 'All sending' })
    expect(emailChip(email({ lastError: 'x', roundups: [weekly] }))).toEqual({ key: 'errors', label: '2 failing' })
    expect(emailChip(email({ enabled: false }))).toEqual({ key: 'off', label: 'Off' })
    expect(emailChip(email({ mailConfigured: false }))).toEqual({ key: 'off', label: 'Off' })
  })

  it('says whether the AI features are working', () => {
    const credit = { pausedUntil: paused }
    expect(aiChip(summaries(), triage())).toEqual({ key: 'ok', label: 'All OK' })
    expect(aiChip(summaries(credit), triage())).toEqual({ key: 'paused', label: 'Summaries paused' })
    expect(aiChip(summaries(), triage(credit))).toEqual({ key: 'paused', label: 'Triage paused' })
    expect(aiChip(summaries(credit), triage(credit))).toEqual({ key: 'paused', label: 'AI paused' })
    expect(aiChip(summaries({ lastError: 'x' }), triage())).toEqual({ key: 'errors', label: 'AI error' })
    expect(aiChip(summaries({ enabled: false }), triage({ configured: false }))).toEqual({ key: 'off', label: 'Off' })
    expect(aiChip(undefined, undefined)).toEqual({ key: 'off', label: 'Off' })
  })
})
