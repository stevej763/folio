import { useSyncExternalStore } from 'react'

export type ThemeChoice = 'system' | 'light' | 'dark'

/** localStorage key; index.html reads the same key before first paint so there's no flash. */
export const THEME_KEY = 'folio-theme'

const listeners = new Set<() => void>()

function read(): ThemeChoice {
  try {
    const stored = localStorage.getItem(THEME_KEY)
    return stored === 'light' || stored === 'dark' ? stored : 'system'
  } catch {
    return 'system'
  }
}

/** System follows prefers-color-scheme (no attribute); Light and Dark override it via html[data-theme]. */
function apply(choice: ThemeChoice) {
  if (choice === 'system') delete document.documentElement.dataset.theme
  else document.documentElement.dataset.theme = choice
}

export function setTheme(choice: ThemeChoice) {
  try {
    if (choice === 'system') localStorage.removeItem(THEME_KEY)
    else localStorage.setItem(THEME_KEY, choice)
  } catch {
    // Storage unavailable (private mode): the choice still applies until the page reloads.
  }
  apply(choice)
  current = choice
  listeners.forEach((listener) => listener())
}

let current: ThemeChoice | null = null

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

function snapshot(): ThemeChoice {
  if (current === null) current = read()
  return current
}

/** The theme choice, shared by every toggle on the page. */
export function useTheme(): [ThemeChoice, (choice: ThemeChoice) => void] {
  return [useSyncExternalStore(subscribe, snapshot, () => 'system'), setTheme]
}
