import { useAiSettings, useSaveAiSettings } from '../api/hooks'

/** The AI features' switches. Each is saved on the server as soon as it is ticked or unticked. */
export function AiSettingsForm() {
  const settings = useAiSettings()
  const save = useSaveAiSettings()
  if (settings.isPending) return <p className="muted">Loading…</p>
  if (settings.isError) {
    return (
      <p className="error" role="alert">
        Couldn’t load the AI settings: {settings.error.message}
      </p>
    )
  }
  // While saving, show what was just chosen.
  const s = { ...settings.data, ...(save.isPending ? save.variables : undefined) }
  const disabled = !s.available || save.isPending
  return (
    <div className="ai-settings">
      <label className="check">
        <input
          type="checkbox"
          checked={s.filingSummaries}
          disabled={disabled}
          onChange={(e) => save.mutate({ filingSummaries: e.target.checked })}
        />
        Filing summaries
      </label>
      <p className="setting-hint">A short summary under each RNS announcement, written by Claude.</p>
      <label className="check">
        <input
          type="checkbox"
          checked={s.newsTriage}
          disabled={disabled}
          onChange={(e) => save.mutate({ newsTriage: e.target.checked })}
        />
        News triage
      </label>
      <p className="setting-hint">Claude rates how relevant each news story is and groups repeat reports.</p>
      {!s.available && (
        <p className="setting-hint">
          Needs a Claude API key: add <code>ANTHROPIC_API_KEY</code> to <code>.env</code> and restart the app.
        </p>
      )}
      {save.isError && (
        <p className="error form-error" role="alert">
          {save.error.message}
        </p>
      )}
    </div>
  )
}
