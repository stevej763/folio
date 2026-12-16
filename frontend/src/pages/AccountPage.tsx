import { useEffect } from 'react'
import { useLocation } from 'react-router'
import { useMe } from '../api/auth'
import { AiSettingsForm } from '../components/AiSettingsForm'
import { ChangePasswordForm } from '../components/ChangePasswordForm'
import { DailyEmailSettingsForm } from '../components/DailyEmailSettingsForm'
import { ProjectionSettingsForm } from '../components/ProjectionSettingsForm'
import { ThemeToggle } from '../components/ThemeToggle'

export function AccountPage() {
  const me = useMe()
  const { hash } = useLocation()
  // /account#projection (from the phone's More sheet): the router doesn't scroll to the fragment itself.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [hash])
  return (
    <div className="page account-page">
      <header className="page-header">
        <h1>Account</h1>
        <p>Signed in as {me.data?.username}.</p>
      </header>
      <section className="panel" aria-labelledby="appearance-heading">
        <h2 id="appearance-heading" className="panel-title">
          Appearance
        </h2>
        <div className="setting-row">
          <p>System follows your device’s light or dark setting.</p>
          <ThemeToggle large />
        </div>
      </section>
      <section className="panel" id="projection" aria-labelledby="projection-heading">
        <h2 id="projection-heading" className="panel-title">
          Projection
        </h2>
        <ProjectionSettingsForm />
      </section>
      <section className="panel" id="email" aria-labelledby="email-heading">
        <h2 id="email-heading" className="panel-title">
          Emails
        </h2>
        <DailyEmailSettingsForm />
      </section>
      <section className="panel" id="ai" aria-labelledby="ai-heading">
        <h2 id="ai-heading" className="panel-title">
          AI features
        </h2>
        <AiSettingsForm />
      </section>
      <section className="panel" aria-labelledby="password-heading">
        <h2 id="password-heading" className="panel-title">
          Change password
        </h2>
        <ChangePasswordForm />
      </section>
    </div>
  )
}
