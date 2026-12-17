import {
  useBankHolidays,
  useEmailSettings,
  useIngestStatus,
  useSnapshotStatus,
  useSummaryStatus,
  useTrading212Status,
  useTriageStatus,
} from '../api/hooks'
import type { ProviderInfo } from '../api/types'
import { type AttentionItem, type HealthSummary, attentionItems, providerState, summariseHealth } from '../lib/health'

export interface Health extends HealthSummary {
  /** Everything to fix, errors first. */
  items: AttentionItem[]
  /** Providers waiting out a rate limit: not problems, but Status says when they resume. */
  rateLimited: ProviderInfo[]
}

/**
 * Whether anything needs attention, for the header, the More sheet and the Status page's To fix list.
 * Unknown while loading; an error with a count of 0 when the status itself can't be loaded (the server is failing).
 */
export function useHealth(): Health {
  const ingest = useIngestStatus()
  const broker = useTrading212Status()
  const email = useEmailSettings()
  const summaries = useSummaryStatus()
  const triage = useTriageStatus()
  const holidays = useBankHolidays()
  const snapshots = useSnapshotStatus()
  const rateLimited = ingest.data?.providers.filter((p) => providerState(p).key === 'limited') ?? []
  if ((ingest.isError && !ingest.data) || (broker.isError && !broker.data)) {
    return { level: 'error', count: 0, items: [], rateLimited }
  }
  const input = {
    ingest: ingest.data,
    broker: broker.data,
    email: email.data,
    summaries: summaries.data,
    triage: triage.data,
    holidays: holidays.data,
    snapshots: snapshots.data,
  }
  return {
    ...summariseHealth(input),
    items: attentionItems(input),
    rateLimited,
  }
}
