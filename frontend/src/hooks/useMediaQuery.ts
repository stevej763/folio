import { useCallback, useSyncExternalStore } from 'react'

/** The phone layout's breakpoint, as in the CSS. */
export const PHONE = '(max-width: 720px)'
/** Touch screens, where nothing can be revealed on hover. */
export const NO_HOVER = '(hover: none)'

/** Whether a media query matches now, updating when it changes. False where matchMedia is missing (tests, SSR). */
export function useMediaQuery(query: string): boolean {
  const subscribe = useCallback(
    (onChange: () => void) => {
      if (typeof window.matchMedia !== 'function') return () => {}
      const list = window.matchMedia(query)
      list.addEventListener('change', onChange)
      return () => list.removeEventListener('change', onChange)
    },
    [query],
  )
  return useSyncExternalStore(
    subscribe,
    () => typeof window.matchMedia === 'function' && window.matchMedia(query).matches,
    () => false,
  )
}
