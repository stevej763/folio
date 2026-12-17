import { useState, type FormEvent } from 'react'
import { useBlockedPublishers, useBlockPublisher, useUnblockPublisher } from '../api/hooks'
import { CloseIcon } from './icons'

/** The publisher blocklist: what's blocked, as removable chips, and a form to block another. */
export function BlockedPublishers() {
  const list = useBlockedPublishers()
  const block = useBlockPublisher()
  const unblock = useUnblockPublisher()
  const [name, setName] = useState('')

  async function submit(e: FormEvent) {
    e.preventDefault()
    await block.mutateAsync(name)
    setName('')
  }

  return (
    <div className="blocked-publishers-section">
      <h3 id="blocked-heading" className="setting-subtitle">
        Blocked publishers
      </h3>
      <p className="setting-hint">
        Articles from these publishers are not stored, and ones already stored are hidden. Names must match the
        publisher shown in the feed (capitals don’t matter).
      </p>
      <ul className="blocked-publishers" aria-labelledby="blocked-heading">
        {list.data?.map((b) => (
          <li key={b.id}>
            {b.name}
            <button
              type="button"
              className="chip-remove"
              aria-label={`Unblock ${b.name}`}
              onClick={() => unblock.mutate(b.id)}
              disabled={unblock.isPending}
            >
              <CloseIcon />
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={submit} className="inline-form">
        <input
          aria-label="Publisher to block"
          placeholder="Publisher name, e.g. StockInvest.us"
          value={name}
          onChange={(e) => setName(e.target.value)}
          required
        />
        <button type="submit" disabled={block.isPending}>
          Block
        </button>
        {block.isError && (
          <span className="error" role="alert">
            {' '}
            {block.error.message}
          </span>
        )}
      </form>
    </div>
  )
}
