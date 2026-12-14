/**
 * The link to use for an article or filing from a third-party feed, or undefined (no link) unless it is
 * an absolute https URL. The backend only stores https links; this also covers ones stored before that.
 */
export function httpsUrl(url: string | null | undefined): string | undefined {
  if (!url) return undefined
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'https:' && parsed.hostname ? url : undefined
  } catch {
    return undefined
  }
}
