import { useEmailSettings, useIngestStatus, useTrading212Status } from '../api/hooks'
import { type HealthSummary, summariseHealth } from '../lib/health'

/**
 * Whether any news, filings or broker source, or the daily email, needs attention, for the header. Unknown while loading;
 * an error with a count of 0 when the status itself can't be loaded (the server is failing).
 */
export function useSourceHealth(): HealthSummary {
  const ingest = useIngestStatus()
  const broker = useTrading212Status()
  const email = useEmailSettings()
  if ((ingest.isError && !ingest.data) || (broker.isError && !broker.data)) return { level: 'error', count: 0 }
  return summariseHealth(ingest.data, broker.data, email.data)
}
