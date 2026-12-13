import type { ReactNode } from 'react'
import { useMe } from '../api/auth'
import { ChangePasswordForm } from './ChangePasswordForm'
import { LoginPage } from '../pages/LoginPage'
import { Wordmark } from './Wordmark'

/** Shows the login page until there is a session, then insists on a real password on first use. */
export function AuthGate({ children }: { children: ReactNode }) {
  const me = useMe()
  if (me.isPending) {
    return (
      <div className="splash" aria-busy="true">
        <Wordmark />
      </div>
    )
  }
  if (me.isError) {
    return (
      <main className="auth-page">
        <div className="auth-card">
          <p className="auth-brand">
            <Wordmark />
          </p>
          <h1 className="auth-title">Can’t reach the server</h1>
          <p className="auth-lede muted">Is the backend running? Check the server, then try again.</p>
          <button type="button" className="button-primary" onClick={() => me.refetch()} disabled={me.isFetching}>
            {me.isFetching ? 'Trying…' : 'Try again'}
          </button>
        </div>
      </main>
    )
  }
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
