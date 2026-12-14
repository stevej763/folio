import { useState, type FormEvent } from 'react'
import { useEmailSettings, useSaveEmailSettings, useSendTestEmail } from '../api/hooks'
import type { EmailSettings } from '../api/types'

const DAY = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' })

function lastSent(settings: EmailSettings): string | null {
  if (!settings.lastSentOn) return null
  return `Last sent ${DAY.format(new Date(`${settings.lastSentOn}T00:00:00Z`))}.`
}

/** The weekday-morning summary email: who gets it, when, and a test send. Saved on the server. */
export function DailyEmailSettingsForm() {
  const settings = useEmailSettings()
  const save = useSaveEmailSettings()
  const test = useSendTestEmail()
  if (settings.isPending) return <p className="muted">Loading…</p>
  if (settings.isError) {
    return (
      <p className="error" role="alert">
        Couldn’t load the email settings: {settings.error.message}
      </p>
    )
  }
  const s = settings.data
  // Keyed on the saved values, so the fields start from them again after a save. The mutations live
  // out here so their "Saved." / error messages survive that remount.
  return <EmailForm key={`${s.enabled}|${s.recipient}|${s.sendTime}`} settings={s} save={save} test={test} />
}

interface FormProps {
  settings: EmailSettings
  save: ReturnType<typeof useSaveEmailSettings>
  test: ReturnType<typeof useSendTestEmail>
}

function EmailForm({ settings: s, save, test }: FormProps) {
  const [enabled, setEnabled] = useState(s.enabled)
  const [recipient, setRecipient] = useState(s.recipient ?? '')
  const [sendTime, setSendTime] = useState(s.sendTime)

  const configured = s.mailConfigured
  const dirty = enabled !== s.enabled || recipient.trim() !== (s.recipient ?? '') || sendTime !== s.sendTime

  async function submit(e: FormEvent) {
    e.preventDefault()
    test.reset()
    await save.mutateAsync({ enabled, recipient: recipient.trim() || null, sendTime })
  }

  return (
    <form className="email-settings" onSubmit={submit}>
      <p className="setting-hint">
        Weekday mornings: the portfolio’s value at the last close, the change since the day before, and the
        biggest movers.
      </p>
      {!configured && (
        <p className="callout" role="note">
          Email isn’t set up. Add <code>SMTP_HOST</code> and its login to <code>.env</code> and restart the app.
        </p>
      )}
      <fieldset className="setting-fields" disabled={!configured}>
        <label className="check">
          <input type="checkbox" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} />
          Send the daily email
        </label>
        <label className="field">
          Send to
          <input
            type="email"
            autoComplete="email"
            value={recipient}
            onChange={(e) => setRecipient(e.target.value)}
            required={enabled}
          />
        </label>
        <label className="field">
          At (London time)
          <input type="time" value={sendTime} onChange={(e) => setSendTime(e.target.value)} required />
        </label>
      </fieldset>
      <div className="email-actions">
        <button type="submit" className="button-primary" disabled={!configured || !dirty || save.isPending}>
          {save.isPending ? 'Saving…' : 'Save'}
        </button>
        <button
          type="button"
          className="button-quiet"
          disabled={!configured || !s.recipient || dirty || test.isPending}
          title={dirty ? 'Save first' : undefined}
          onClick={() => {
            save.reset()
            test.mutate()
          }}
        >
          {test.isPending ? 'Sending…' : 'Send test email'}
        </button>
      </div>
      {save.isError && (
        <p className="error form-error" role="alert">
          {save.error.message}
        </p>
      )}
      {test.isError && (
        <p className="error form-error" role="alert">
          {test.error.message}
        </p>
      )}
      {save.isSuccess && !dirty && (
        <p role="status" className="form-success">
          Saved.
        </p>
      )}
      {test.isSuccess && (
        <p role="status" className="form-success">
          Test email sent to {s.recipient}.
        </p>
      )}
      {configured && (s.lastError || s.lastSentOn) && (
        <p className={s.lastError ? 'error form-error' : 'setting-hint'}>
          {s.lastError ? `The last send failed: ${s.lastError}` : lastSent(s)}
          {s.from && !s.lastError && ` Sent from ${s.from}.`}
        </p>
      )}
    </form>
  )
}
