import { useMe } from '../api/auth'
import { ChangePasswordForm } from '../components/ChangePasswordForm'
import { ProjectionSettingsForm } from '../components/ProjectionSettingsForm'
import { ThemeToggle } from '../components/ThemeToggle'

export function AccountPage() {
  const me = useMe()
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
      <section className="panel" aria-labelledby="projection-heading">
        <h2 id="projection-heading" className="panel-title">
          Projection
        </h2>
        <ProjectionSettingsForm />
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
