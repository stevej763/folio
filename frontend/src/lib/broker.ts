import type { AccountFigures, BrokerAccount, BrokerAccountStatus, Trading212Status } from '../api/types'

export const ACCOUNT_LABEL: Record<BrokerAccount, string> = { ISA: 'Stocks ISA', INVEST: 'Invest' }

/** Totals of one figure across accounts, when they share a currency; null if any is missing. */
export function sumFigure(
  accounts: BrokerAccountStatus[],
  pick: (f: AccountFigures) => number | null,
): { amount: number; currency: string } | null {
  const figures = accounts.map((a) => a.figures)
  if (figures.length === 0 || figures.some((f) => !f || pick(f) === null)) return null
  const currency = figures[0]!.currency
  if (figures.some((f) => f!.currency !== currency)) return null
  return { amount: figures.reduce((sum, f) => sum + pick(f!)!, 0), currency }
}

/** The most recent successful sync across accounts. */
export function lastSynced(status: Trading212Status): string | null {
  return status.accounts.reduce<string | null>(
    (latest, a) => (a.lastSyncedAt && (!latest || a.lastSyncedAt > latest) ? a.lastSyncedAt : latest),
    null,
  )
}

/** The configured Trading 212 accounts, e.g. "Stocks ISA + Invest". */
export function accountNames(status: Trading212Status): string {
  return status.accounts.map((a) => ACCOUNT_LABEL[a.account]).join(' + ')
}

/** An account's sync state for the Status page, and the error lines to show under the table. */
export function accountState(
  status: Trading212Status,
  a: BrokerAccountStatus,
): { key: 'syncing' | 'errors' | 'ok' | 'waiting'; label: string; errors: string[] } {
  const errors = [
    a.lastError,
    a.orders.lastError && `Orders: ${a.orders.lastError}`,
    a.dividends.lastError && `Dividends: ${a.dividends.lastError}`,
    a.transactions.lastError && `Deposits: ${a.transactions.lastError}`,
  ].filter((e): e is string => !!e)
  if (status.running) return { key: 'syncing', label: 'Syncing', errors }
  if (errors.length > 0) return { key: 'errors', label: 'Errors', errors }
  if (a.lastSyncedAt) return { key: 'ok', label: 'OK', errors }
  return { key: 'waiting', label: 'Waiting', errors }
}
