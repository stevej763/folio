import type {
  BankHolidayStatus,
  EmailSettings,
  IngestStatus,
  ProviderInfo,
  SnapshotStatus,
  SummaryStatus,
  Trading212Status,
  TriageStatus,
} from '../api/types'
import { ACCOUNT_LABEL } from './broker'
import { EMAIL_NAMES } from './emails'
import { formatLondonClock, formatLondonTime, londonDayKey } from './format'

export type ProviderStateKey = 'off' | 'limited' | 'errors' | 'ok' | 'waiting'

/** One news or filings source's state, as the Status page shows it. A rate limit clears itself, so it's grey, not a fault. */
export function providerState(p: ProviderInfo): {
  key: ProviderStateKey
  label: string
} {
  if (!p.enabled) return { key: 'off', label: 'Off (not configured)' }
  if (p.pausedUntil) return { key: 'limited', label: 'Rate limited' }
  if (p.lastRun && p.lastRun.failures > 0) return { key: 'errors', label: 'Errors' }
  if (p.lastRun) return { key: 'ok', label: 'OK' }
  return { key: 'waiting', label: 'Waiting for first run' }
}

/** When a rate-limited provider resumes, for the Last run cell: "12:30", or with the date when it isn't today. */
export function resumesAt(p: ProviderInfo, now: Date = new Date()): string | null {
  if (!p.pausedUntil) return null
  return londonDayKey(p.pausedUntil) === londonDayKey(now)
    ? formatLondonClock(p.pausedUntil)
    : formatLondonTime(p.pausedUntil)
}

const SEVERITY: Record<string, number> = { errors: 5, paused: 4, syncing: 3, waiting: 2, limited: 1, ok: 1, off: 0 }

/** The state a card's pill shows: the worst of its rows'. */
export function worstState<K extends string>(keys: K[]): K | undefined {
  return keys.reduce<K | undefined>(
    (worst, k) => (worst === undefined || (SEVERITY[k] ?? 0) > (SEVERITY[worst] ?? 0) ? k : worst),
    undefined,
  )
}

/** One email's switch and last send: the daily one's, or a round-up's. */
interface EmailRecord {
  enabled: boolean
  lastSentOn: string | null
  lastError: string | null
}

/**
 * An email's state for the Status page: failing only while it's switched on and the last send failed. Given
 * just the settings, it's the daily email's; given a round-up too, that round-up's.
 */
export function emailState(e: EmailSettings, email: EmailRecord = e): { key: ProviderStateKey; label: string } {
  if (!e.mailConfigured) return { key: 'off', label: 'Off (not configured)' }
  if (!email.enabled) return { key: 'off', label: 'Off' }
  if (email.lastError) return { key: 'errors', label: 'Failing' }
  if (email.lastSentOn) return { key: 'ok', label: 'OK' }
  return { key: 'waiting', label: 'Waiting for first send' }
}

/** Whether any email (the daily one or a round-up) is switched on and failing. */
export function anyEmailFailing(e: EmailSettings): boolean {
  return [e, ...(e.roundups ?? [])].some((r) => emailState(e, r).key === 'errors')
}

export type HealthLevel = 'ok' | 'warning' | 'error' | 'unknown'

export interface HealthSummary {
  level: HealthLevel
  /** Problems the user can act on. Rate limits aren't among them. */
  count: number
}

export type AttentionArea = 'broker' | 'sources' | 'emails' | 'ai' | 'jobs'

export interface AttentionItem {
  /** Stable, e.g. 'source:companies-house'. */
  id: string
  area: AttentionArea
  level: 'error' | 'warning'
  /** Drives the state-pill. */
  state: ProviderStateKey | 'paused'
  title: string
  /** One sentence. */
  detail: string
  action?:
    | { kind: 'run'; provider: string }
    | { kind: 'sync-broker' }
    | { kind: 'sync-holidays' }
    | { kind: 'link'; to: string; label: string }
}

interface AttentionInput {
  ingest?: IngestStatus
  broker?: Trading212Status
  email?: EmailSettings
  summaries?: SummaryStatus
  triage?: TriageStatus
  holidays?: BankHolidayStatus
  snapshots?: SnapshotStatus
}

function providerDetail(p: ProviderInfo, ingest: IngestStatus): string {
  const failing = ingest.cursors.filter((c) => c.provider === p.name && c.lastError)
  if (failing.length === 0) return 'The last run failed.'
  const worked = failing.flatMap((c) => (c.lastSuccessAt ? [c.lastSuccessAt] : [])).sort()[0]
  const what = `${failing.length} ${failing.length === 1 ? 'company' : 'companies'} failing to fetch`
  return worked ? `${what} since ${formatLondonClock(worked)}.` : `${what}.`
}

/**
 * Everything the user can act on, errors first. The Status page's To fix list, the header pill and the More
 * sheet all read this, so they always agree. A rate-limited provider is never listed: it clears on its own.
 */
export function attentionItems({
  ingest,
  broker,
  email,
  summaries,
  triage,
  holidays,
  snapshots,
}: AttentionInput): AttentionItem[] {
  const items: AttentionItem[] = []

  for (const p of ingest?.providers ?? []) {
    if (providerState(p).key !== 'errors') continue
    items.push({
      id: `source:${p.name}`,
      area: 'sources',
      level: 'error',
      state: 'errors',
      title: p.name,
      detail: providerDetail(p, ingest!),
      action: { kind: 'run', provider: p.name },
    })
  }

  for (const a of broker?.accounts ?? []) {
    const error = a.lastError ?? a.orders.lastError ?? a.dividends.lastError ?? a.transactions.lastError
    if (!error) continue
    items.push({
      id: `broker:${a.account}`,
      area: 'broker',
      level: 'error',
      state: 'errors',
      title: `Trading 212 ${ACCOUNT_LABEL[a.account]}`,
      detail: `The last sync failed: ${error}`,
      action: { kind: 'sync-broker' },
    })
  }

  if (email) {
    const emails = [
      { id: 'daily', kind: 'DAILY' as const, record: email },
      ...(email.roundups ?? []).map((r) => ({
        id: r.kind.toLowerCase(),
        kind: r.kind,
        record: r,
      })),
    ]
    for (const { id, kind, record } of emails) {
      if (emailState(email, record).key !== 'errors') continue
      items.push({
        id: `email:${id}`,
        area: 'emails',
        level: 'error',
        state: 'errors',
        title: EMAIL_NAMES[kind],
        detail: `The last send failed: ${record.lastError}`,
        action: {
          kind: 'link',
          to: '/settings#email',
          label: 'Email settings',
        },
      })
    }
  }

  const ai: [string, SummaryStatus | TriageStatus | undefined][] = [
    ['Filing summaries', summaries],
    ['News triage', triage],
  ]
  for (const [title, s] of ai) {
    if (!s || !s.enabled || !s.configured) continue
    const action = {
      kind: 'link' as const,
      to: '/settings#ai',
      label: 'AI settings',
    }
    if (s.pausedUntil) {
      items.push({
        id: `ai:${title}`,
        area: 'ai',
        level: 'warning',
        state: 'paused',
        title,
        detail: `Paused until ${formatLondonTime(s.pausedUntil)}: the Claude API account is out of credit.`,
        action,
      })
    } else if (s.lastError) {
      items.push({
        id: `ai:${title}`,
        area: 'ai',
        level: 'error',
        state: 'errors',
        title,
        detail: s.lastError,
        action,
      })
    }
  }

  if (holidays?.lastSync?.error) {
    items.push({
      id: 'job:bank-holidays',
      area: 'jobs',
      level: 'warning',
      state: 'errors',
      title: 'Bank holidays',
      detail: `The last sync failed: ${holidays.lastSync.error}`,
      action: { kind: 'sync-holidays' },
    })
  }

  const skipped = snapshots?.lastRun?.skipped ?? []
  if (skipped.length > 0) {
    items.push({
      id: 'job:snapshot',
      area: 'jobs',
      level: 'warning',
      state: 'errors',
      title: 'Portfolio snapshot',
      detail: `Last run skipped ${skipped.join('; ')}.`,
    })
  }

  // Stable, so errors come first and the rules' order is kept within each level.
  return [...items.filter((i) => i.level === 'error'), ...items.filter((i) => i.level === 'warning')]
}

/**
 * Whether anything needs attention, for the header: the count of {@link attentionItems}, red if any is an
 * error and amber if there are only warnings. Unknown until the sources and the broker are loaded.
 */
export function summariseHealth(input: AttentionInput): HealthSummary {
  if (!input.ingest || !input.broker) return { level: 'unknown', count: 0 }
  const items = attentionItems(input)
  const level = items.some((i) => i.level === 'error') ? 'error' : items.length > 0 ? 'warning' : 'ok'
  return { level, count: items.length }
}

export interface Chip {
  key: 'ok' | 'errors' | 'paused' | 'off'
  label: string
}

/** The Emails section's chip on Settings: whether the emails that are switched on are getting out. */
export function emailChip(e: EmailSettings): Chip {
  const records = [e, ...(e.roundups ?? [])]
  if (!e.mailConfigured || !records.some((r) => r.enabled)) return { key: 'off', label: 'Off' }
  const failing = records.filter((r) => emailState(e, r).key === 'errors').length
  return failing > 0 ? { key: 'errors', label: `${failing} failing` } : { key: 'ok', label: 'All sending' }
}

/** The News & filings section's chip on Settings: whether the AI features that are switched on are working. */
export function aiChip(summaries?: SummaryStatus, triage?: TriageStatus): Chip {
  const active = (s?: SummaryStatus | TriageStatus) => !!s && s.enabled && s.configured
  const on = { summaries: active(summaries) ? summaries : undefined, triage: active(triage) ? triage : undefined }
  if (!on.summaries && !on.triage) return { key: 'off', label: 'Off' }
  if (on.summaries?.lastError && !on.summaries.pausedUntil) return { key: 'errors', label: 'AI error' }
  if (on.triage?.lastError && !on.triage.pausedUntil) return { key: 'errors', label: 'AI error' }
  if (on.summaries?.pausedUntil && on.triage?.pausedUntil) return { key: 'paused', label: 'AI paused' }
  if (on.summaries?.pausedUntil) return { key: 'paused', label: 'Summaries paused' }
  if (on.triage?.pausedUntil) return { key: 'paused', label: 'Triage paused' }
  return { key: 'ok', label: 'All OK' }
}
