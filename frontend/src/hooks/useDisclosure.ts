import { useCallback, useEffect, useId, useRef, useState } from 'react'

/**
 * A button that shows and hides a panel (a menu or a popover): Escape closes it and returns focus to
 * the button, and so does a click anywhere outside the button and the panel (without moving focus).
 * Spread `buttonProps` on the button and `panelProps` on the panel, and render the panel only when `open`.
 */
export function useDisclosure<B extends HTMLElement = HTMLButtonElement, P extends HTMLElement = HTMLDivElement>() {
  const [open, setOpen] = useState(false)
  const id = useId()
  const buttonRef = useRef<B>(null)
  const panelRef = useRef<P>(null)
  const close = useCallback(() => setOpen(false), [])
  const show = useCallback(() => setOpen(true), [])
  const toggle = useCallback(() => setOpen((o) => !o), [])

  useEffect(() => {
    if (!open) return
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== 'Escape') return
      setOpen(false)
      buttonRef.current?.focus()
    }
    function onPointerDown(e: PointerEvent) {
      const target = e.target as Node
      if (buttonRef.current?.contains(target) || panelRef.current?.contains(target)) return
      setOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('pointerdown', onPointerDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('pointerdown', onPointerDown)
    }
  }, [open])

  return {
    open,
    close,
    show,
    toggle,
    buttonProps: { ref: buttonRef, 'aria-expanded': open, 'aria-controls': id, onClick: toggle },
    panelProps: { ref: panelRef, id },
  }
}
