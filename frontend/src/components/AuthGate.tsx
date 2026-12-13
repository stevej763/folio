import type { ReactNode } from 'react'
import { useMe } from '../api/auth'
import { LoginPage } from '../pages/LoginPage'

/** Shows the login page until there is a session (or login is switched off on the server). */
export function AuthGate({ children }: { children: ReactNode }) {
  const me = useMe()
  if (me.isPending) return null
  if (me.isError) return <p>Can’t reach the server. Is the backend running?</p>
  if (me.data === null) return <LoginPage />
  return <>{children}</>
}
