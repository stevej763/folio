import { useState, type FormEvent } from 'react'
import { useChangePassword } from '../api/auth'

const MIN_LENGTH = 10

interface Props {
  currentLabel?: string
  onDone?: () => void
}

export function ChangePasswordForm({ currentLabel = 'Current password', onDone }: Props) {
  const change = useChangePassword()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const mismatch = repeat.length > 0 && next !== repeat

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (mismatch) return
    await change.mutateAsync({ currentPassword: current, newPassword: next })
    setCurrent('')
    setNext('')
    setRepeat('')
    onDone?.()
  }

  return (
    <form onSubmit={submit} className="change-password auth-form">
      <label className="field">
        {currentLabel}
        <input
          type="password"
          autoComplete="current-password"
          value={current}
          onChange={(e) => setCurrent(e.target.value)}
          required
        />
      </label>
      <label className="field">
        New password (at least {MIN_LENGTH} characters)
        <input
          type="password"
          autoComplete="new-password"
          minLength={MIN_LENGTH}
          value={next}
          onChange={(e) => setNext(e.target.value)}
          required
        />
      </label>
      <label className="field">
        Repeat new password
        <input
          type="password"
          autoComplete="new-password"
          value={repeat}
          onChange={(e) => setRepeat(e.target.value)}
          required
        />
      </label>
      {mismatch && <p className="error form-error">The new passwords don’t match.</p>}
      <button type="submit" className="button-primary" disabled={change.isPending || mismatch}>
        {change.isPending ? 'Saving…' : 'Save password'}
      </button>
      {change.isError && (
        <p className="error form-error" role="alert">
          {change.error.message}
        </p>
      )}
      {change.isSuccess && (
        <p role="status" className="form-success">
          Password changed.
        </p>
      )}
    </form>
  )
}
