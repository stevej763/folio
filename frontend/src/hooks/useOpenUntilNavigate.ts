import { useState } from 'react'
import { useLocation } from 'react-router'

/** Open / closed state that closes itself when the route (path or hash) changes, e.g. for the More sheet. */
export function useOpenUntilNavigate(): [boolean, (open: boolean) => void] {
  const { pathname, hash } = useLocation()
  const here = pathname + hash
  const [state, setState] = useState({ open: false, at: here })
  const open = state.open && state.at === here
  return [open, (next: boolean) => setState({ open: next, at: here })]
}
