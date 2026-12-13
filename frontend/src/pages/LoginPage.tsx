import { useState, type FormEvent } from 'react'
import { useLogin } from '../api/auth'
import { Wordmark } from '../components/Wordmark'

export function LoginPage() {
  const login = useLogin()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')

  function submit(e: FormEvent) {
    e.preventDefault()
    login.mutate({ username, password })
  }

  return (
    <main className="login-page auth-page">
      <div className="auth-card">
        <h1 className="auth-brand">
          <Wordmark />
        </h1>
        <p className="auth-lede muted">Sign in to see your holdings and the latest news for your companies.</p>
        <form onSubmit={submit} className="auth-form">
          <label className="field">
            Username
            <input autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} required />
          </label>
          <label className="field">
            Password
            <input
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </label>
          <button type="submit" className="button-primary" disabled={login.isPending}>
            {login.isPending ? 'Signing in…' : 'Sign in'}
          </button>
          {login.isError && (
            <p className="error form-error" role="alert">
              {login.error.message}
            </p>
          )}
        </form>
      </div>
    </main>
  )
}
