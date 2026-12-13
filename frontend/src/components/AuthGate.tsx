import type { ReactNode } from 'react'
import { useMe } from '../api/auth'
import { ChangePasswordForm } from './ChangePasswordForm'
import { LoginPage } from '../pages/LoginPage'
import { Wordmark } from './Wordmark'

/** Shows the login page until there is a session, then insists on a real password on first use. */
export function AuthGate({ children }: { children: ReactNode }) {
  const me = useMe()
  if (me.isPending) return null
  if (me.isError) return <p>Can’t reach the server. Is the backend running?</p>
  if (me.data === null) return <LoginPage />
  if (me.data.passwordChangeRequired) {
    return (
      <main className="login-page auth-page">
        <div className="auth-card">
          <p className="auth-brand">
            <Wordmark />
          </p>
          <h1 className="auth-title">Choose your password</h1>
          <p className="auth-lede muted">
            You signed in with the default password. Choose your own to continue; the default stops working once you do.
          </p>
          <ChangePasswordForm currentLabel="Default password" />
        </div>
      </main>
    )
  }
  return <>{children}</>
}
