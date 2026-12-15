import type { ReactNode } from 'react'
import { AiIcon } from './icons'

/** Text written by an AI. Always show it through this, so it can't appear without its flag. */
export function AiText({ children }: { children: ReactNode }) {
  return (
    <p className="ai-text">
      <span
        className="ai-badge"
        role="img"
        aria-label="AI generated"
        title="AI generated, so it can be wrong. Check the original."
      >
        <AiIcon />
      </span>{' '}
      {children}
    </p>
  )
}
