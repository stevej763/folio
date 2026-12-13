import { useTheme, type ThemeChoice } from '../hooks/useTheme'

const CHOICES: { value: ThemeChoice; label: string }[] = [
  { value: 'system', label: 'System' },
  { value: 'light', label: 'Light' },
  { value: 'dark', label: 'Dark' },
]

/** System / Light / Dark. */
export function ThemeToggle({ large = false }: { large?: boolean }) {
  const [theme, setTheme] = useTheme()
  return (
    <div className={`theme-toggle${large ? ' large' : ''}`} role="group" aria-label="Theme">
      {CHOICES.map((c) => (
        <button key={c.value} type="button" aria-pressed={theme === c.value} onClick={() => setTheme(c.value)}>
          {c.label}
        </button>
      ))}
    </div>
  )
}
