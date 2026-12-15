import { useState, type FormEvent } from 'react'
import { useEmailPreview, useEmailSettings, useSaveEmailSettings, useSendTestEmail } from '../api/hooks'
import type { EmailKind, EmailPreview, EmailSettings, RoundupKind } from '../api/types'
import { EMAIL_NAMES, ROUNDUPS } from '../lib/emails'

const DAY = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' })

function lastSent(settings: EmailSettings): string | null {
  if (!settings.lastSentOn) return null
  return `Last sent ${DAY.format(new Date(`${settings.lastSentOn}T00:00:00Z`))}.`
}

type RoundupFlags = Record<RoundupKind, boolean>

function roundupFlags(s: EmailSettings): RoundupFlags {
  const flags: RoundupFlags = { WEEKLY: false, MONTHLY: false, YEARLY: false }
  for (const r of s.roundups ?? []) flags[r.kind] = r.enabled
  return flags
}

/** The emails: who gets them, when, which are on, and a preview or test send of each. Saved on the server. */
export function DailyEmailSettingsForm() {
  const settings = useEmailSettings()
  const save = useSaveEmailSettings()
  const test = useSendTestEmail()
  const preview = useEmailPreview()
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
  return (
    <>
      <EmailForm
        key={`${s.enabled}|${s.recipient}|${s.sendTime}|${JSON.stringify(roundupFlags(s))}|${s.whatHappened}`}
        settings={s}
        save={save}
        test={test}
        preview={preview}
      />
      {preview.data && <Preview email={preview.data} onClose={() => preview.reset()} />}
    </>
  )
}

interface FormProps {
  settings: EmailSettings
  save: ReturnType<typeof useSaveEmailSettings>
  test: ReturnType<typeof useSendTestEmail>
  preview: ReturnType<typeof useEmailPreview>
}

function EmailForm({ settings: s, save, test, preview }: FormProps) {
  const [enabled, setEnabled] = useState(s.enabled)
  const [recipient, setRecipient] = useState(s.recipient ?? '')
  const [sendTime, setSendTime] = useState(s.sendTime)
  const saved = roundupFlags(s)
  const [roundups, setRoundups] = useState<RoundupFlags>(saved)
  const [whatHappened, setWhatHappened] = useState(s.whatHappened)
  const [kind, setKind] = useState<EmailKind>('DAILY')

  const configured = s.mailConfigured
  const anyOn = enabled || ROUNDUPS.some((r) => roundups[r.kind])
  const dirty =
    enabled !== s.enabled ||
    recipient.trim() !== (s.recipient ?? '') ||
    sendTime !== s.sendTime ||
    whatHappened !== s.whatHappened ||
    ROUNDUPS.some((r) => roundups[r.kind] !== saved[r.kind])
  const failures = (s.roundups ?? []).filter((r) => r.lastError)

  async function submit(e: FormEvent) {
    e.preventDefault()
    test.reset()
    await save.mutateAsync({ enabled, recipient: recipient.trim() || null, sendTime, roundups, whatHappened })
  }

  return (
    <form className="email-settings" onSubmit={submit}>
      <p className="setting-hint">
        The daily update goes out on weekday mornings, except bank holidays: the portfolio’s value at the last close,
        the change since the day before, how that compares with the FTSE 100, FTSE 250 and S&amp;P 500, and the biggest
        movers. The round-ups add dividends, trades, the best and worst days and, for the week and month ahead, the
        dividends expected from what you hold. All go out at the same time.
      </p>
      {!configured && (
        <p className="callout" role="note">
          Email isn’t set up. Add <code>SMTP_HOST</code> and its login to <code>.env</code> and restart the app.
        </p>
      )}
      <fieldset className="setting-fields" disabled={!configured}>
        <label className="check">
          <input type="checkbox" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} />
          Daily update
        </label>
        {ROUNDUPS.map((r) => (
          <label key={r.kind} className="check">
            <input
              type="checkbox"
              checked={roundups[r.kind]}
              onChange={(e) => setRoundups({ ...roundups, [r.kind]: e.target.checked })}
            />
            {r.label}
          </label>
        ))}
      </fieldset>
      <ul className="setting-hint email-schedule">
        {ROUNDUPS.map((r) => (
          <li key={r.kind}>
            <strong>{r.label}:</strong> {r.when}.
          </li>
        ))}
      </ul>
      <fieldset className="setting-fields">
        <label className="check">
          <input
            type="checkbox"
            checked={whatHappened}
            disabled={!s.aiAvailable}
            onChange={(e) => setWhatHappened(e.target.checked)}
          />
          Add an AI “What happened” paragraph
        </label>
      </fieldset>
      <p className="setting-hint">
        {s.aiAvailable ? (
          'A few sentences in the daily, weekly and monthly emails, written by Claude from the filings and headlines for your holdings.'
        ) : (
          <>
            Needs a Claude API key: add <code>ANTHROPIC_API_KEY</code> to <code>.env</code> and restart the app.
          </>
        )}
      </p>
      <fieldset className="setting-fields" disabled={!configured}>
        <label className="field">
          Send to
          <input
            type="email"
            autoComplete="email"
            value={recipient}
            onChange={(e) => setRecipient(e.target.value)}
            required={anyOn}
          />
        </label>
        <label className="field">
          At (London time)
          <input type="time" value={sendTime} onChange={(e) => setSendTime(e.target.value)} required />
        </label>
      </fieldset>
      <div className="email-actions">
        <button type="submit" className="button-primary" disabled={!dirty || save.isPending}>
          {save.isPending ? 'Saving…' : 'Save'}
        </button>
        <button
          type="button"
          className="button-quiet"
          disabled={!configured || !s.recipient || dirty || test.isPending}
          title={dirty ? 'Save first' : undefined}
          onClick={() => {
            save.reset()
            test.mutate(kind)
          }}
        >
          {test.isPending ? 'Sending…' : 'Send test email'}
        </button>
        <button
          type="button"
          className="button-quiet"
          disabled={preview.isPending}
          onClick={() => preview.mutate(kind)}
        >
          {preview.isPending ? 'Loading…' : preview.data ? 'Refresh preview' : 'Preview'}
        </button>
        <select
          aria-label="Which email"
          value={kind}
          onChange={(e) => {
            setKind(e.target.value as EmailKind)
            test.reset()
          }}
        >
          {(Object.keys(EMAIL_NAMES) as EmailKind[]).map((k) => (
            <option key={k} value={k}>
              {EMAIL_NAMES[k]}
            </option>
          ))}
        </select>
      </div>
      {preview.isError && (
        <p className="error form-error" role="alert">
          {preview.error.message}
        </p>
      )}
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
          Test {EMAIL_NAMES[kind].toLowerCase()} sent to {s.recipient}.
        </p>
      )}
      {configured && (s.lastError || s.lastSentOn) && (
        <p className={s.lastError ? 'error form-error' : 'setting-hint'}>
          {s.lastError ? `The last send failed: ${s.lastError}` : lastSent(s)}
          {s.from && !s.lastError && ` Sent from ${s.from}.`}
        </p>
      )}
      {configured &&
        failures.map((r) => (
          <p key={r.kind} className="error form-error">
            The last {EMAIL_NAMES[r.kind].toLowerCase()} failed: {r.lastError}
          </p>
        ))}
    </form>
  )
}

/** Today's email as it would arrive, shown in a sandboxed frame so its styles stay its own. */
function Preview({ email, onClose }: { email: EmailPreview; onClose: () => void }) {
  return (
    <section className="email-preview" aria-label="Email preview">
      <dl className="email-headers">
        <dt>Subject</dt>
        <dd>{email.subject}</dd>
        <dt>From</dt>
        <dd>{email.from ? `Folio <${email.from}>` : 'Not set up'}</dd>
        <dt>To</dt>
        <dd>{email.to ?? 'No recipient saved'}</dd>
      </dl>
      <iframe title="Email preview" className="email-frame" sandbox="" srcDoc={email.html} />
      <p className="setting-hint">
        Built from the latest snapshot; a round-up previewed before its period ends covers it so far. Nothing was sent.{' '}
        <button type="button" className="button-quiet" onClick={onClose}>
          Close preview
        </button>
      </p>
    </section>
  )
}
