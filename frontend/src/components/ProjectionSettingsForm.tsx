import { useProjectionSettings, type ProjectionMode, type ProjectionSettings } from '../hooks/useProjectionSettings'

const MODES: { value: ProjectionMode; label: string; hint: string }[] = [
  { value: 'scenario', label: 'Scenario bands', hint: 'Three fixed yearly returns: low, expected and high.' },
  {
    value: 'montecarlo',
    label: 'Monte Carlo',
    hint: 'Thousands of random paths with year-to-year swings; shows the 10th, 50th and 90th percentiles.',
  },
]

type NumberKey = { [K in keyof ProjectionSettings]: ProjectionSettings[K] extends number ? K : never }[keyof ProjectionSettings]

/** How the Performance page projects the portfolio. Saved in this browser. */
export function ProjectionSettingsForm() {
  const [settings, update] = useProjectionSettings()

  const number = (key: NumberKey, label: string, opts: { min?: number; max?: number; step?: number } = {}) => (
    <label className="field">
      {label}
      <input
        type="number"
        min={opts.min}
        max={opts.max}
        step={opts.step ?? 0.5}
        value={settings[key]}
        onChange={(e) => {
          const n = Number(e.target.value)
          if (e.target.value !== '' && Number.isFinite(n)) update({ [key]: n })
        }}
      />
    </label>
  )

  return (
    <div className="projection-settings">
      <div className="setting-row">
        <p>{MODES.find((m) => m.value === settings.mode)?.hint}</p>
        <div className="theme-toggle large" role="group" aria-label="Projection method">
          {MODES.map((m) => (
            <button key={m.value} type="button" aria-pressed={settings.mode === m.value} onClick={() => update({ mode: m.value })}>
              {m.label}
            </button>
          ))}
        </div>
      </div>
      <div className="setting-fields">
        {settings.mode === 'scenario' ? (
          <>
            {number('low', 'Low return (% a year)', { min: -10, max: 30 })}
            {number('expected', 'Expected return (% a year)', { min: -10, max: 30 })}
            {number('high', 'High return (% a year)', { min: -10, max: 30 })}
          </>
        ) : (
          <>
            {number('expected', 'Average return (% a year)', { min: -10, max: 30 })}
            {number('volatility', 'Volatility (% a year)', { min: 0, max: 60 })}
            {number('runs', 'Runs', { min: 100, max: 10_000, step: 100 })}
          </>
        )}
        {number('inflation', 'Inflation (% a year)', { min: 0, max: 20, step: 0.1 })}
        {number('years', 'Default years', { min: 1, max: 60, step: 1 })}
      </div>
      <div className="setting-fields">
        <label className="check">
          <input type="checkbox" checked={settings.real} onChange={(e) => update({ real: e.target.checked })} />
          Show in today’s money by default
        </label>
        <label className="check">
          <input
            type="checkbox"
            checked={settings.reinvestDividends}
            onChange={(e) => update({ reinvestDividends: e.target.checked })}
          />
          Reinvest dividends by default
        </label>
        <button type="button" className="button-quiet" onClick={() => update(null)}>
          Reset to defaults
        </button>
      </div>
    </div>
  )
}
