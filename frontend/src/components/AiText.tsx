import type { ReactNode } from 'react'

/** Text written by an AI. Always show it through this, so it can't appear without its flag. */
export function AiText({ children }: { children: ReactNode }) {
  return (
    <p className="ai-text">
      <span className="ai-badge" title="Written by AI, so it can be wrong. Check the original.">
        AI generated
      </span>{' '}
      {children}
    </p>
  )
}
