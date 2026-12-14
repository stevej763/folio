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
