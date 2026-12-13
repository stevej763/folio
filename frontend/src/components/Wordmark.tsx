import { APP_NAME } from '../lib/brand'

/** The product mark and name. The mark is decorative; the name is the accessible text. */
export function Wordmark() {
  return (
    <span className="wordmark">
      <svg className="wordmark-mark" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
        <rect x="1" y="1" width="22" height="22" rx="5" className="wordmark-tile" />
        <path d="M5 16.5 9.5 12l3 3L19 8.5" className="wordmark-line" />
      </svg>
      <span className="wordmark-name">{APP_NAME}</span>
    </span>
  )
}
