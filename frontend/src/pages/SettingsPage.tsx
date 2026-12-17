import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { useLogout, useMe } from '../api/auth'
import { useEmailSettings, useSummaryStatus, useTrading212Status, useTriageStatus } from '../api/hooks'
import { AiSettingsForm } from '../components/AiSettingsForm'
import { BlockedPublishers } from '../components/BlockedPublishers'
import { ChangePasswordForm } from '../components/ChangePasswordForm'
import { DailyEmailSettingsForm } from '../components/DailyEmailSettingsForm'
import { ProjectionSettingsForm } from '../components/ProjectionSettingsForm'
import { ThemeToggle } from '../components/ThemeToggle'
import { PHONE, useMediaQuery } from '../hooks/useMediaQuery'
import { accountNames } from '../lib/broker'
import { aiChip, emailChip, type Chip } from '../lib/health'

const SECTIONS = [
  { id: 'general', label: 'General' },
  { id: 'portfolio', label: 'Portfolio' },
  { id: 'email', label: 'Emails' },
  { id: 'news', label: 'News & filings' },
  { id: 'account', label: 'Account' },
] as const

/** /account was this page's old address, and emails already sent link to it (with a hash, e.g. #email). */
export function AccountRedirect() {
  const { hash } = useLocation()
  return <Navigate to={`/settings${hash}`} replace />
}

/** What you choose: every form and switch. Whether it's all working is on the Status page. */
export function SettingsPage() {
  const { hash } = useLocation()
  const emailSettings = useEmailSettings().data
  const aiStatus = { summaries: useSummaryStatus().data, triage: useTriageStatus().data }
  const emails = emailSettings ? emailChip(emailSettings) : undefined
  const ai = aiChip(aiStatus.summaries, aiStatus.triage)
  const active = useActiveSection()

  // /settings#projection (from the Dashboard, or an old /account link): the router doesn't scroll to the fragment itself.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView?.()
  }, [hash])

  return (
    <div className="page settings-page">
      <header className="page-header">
        <h1>Settings</h1>
        <p>
          How Folio works for you. To see whether it’s all running, go to <Link to="/status">Status</Link>.
        </p>
      </header>
      <div className="settings-layout">
        <nav className="settings-nav" aria-label="Settings sections">
          <ul>
            {SECTIONS.map((s) => (
              <li key={s.id}>
                <a href={`#${s.id}`} aria-current={active === s.id ? 'true' : undefined}>
                  {s.label}
                  {s.id === 'news' && ai.key !== 'ok' && ai.key !== 'off' && (
                    <span className="nav-dot" data-state={ai.key} role="img" aria-label={ai.label} />
                  )}
                </a>
              </li>
            ))}
          </ul>
        </nav>
        <div className="settings-content">
          <section className="panel" id="general" aria-labelledby="general-heading">
            <h2 className="panel-title">
              <span id="general-heading">General</span>
            </h2>
            <div className="setting-row">
              <p>
                <strong>Theme</strong>
                <br />
                System follows your device’s light or dark setting.
              </p>
              <ThemeToggle large />
            </div>
          </section>

          <section className="panel" id="portfolio" aria-labelledby="portfolio-heading">
            <h2 className="panel-title">
              <span id="portfolio-heading">Portfolio</span>
              <span className="panel-meta">Projection on the Performance page</span>
            </h2>
            <div id="projection">
              <ProjectionSettingsForm />
            </div>
          </section>

          <section className="panel" id="email" aria-labelledby="email-heading">
            <h2 className="panel-title">
              <span id="email-heading">Emails</span>
              {emails && <StatusChip chip={emails} to="/status#emails" />}
            </h2>
            <DailyEmailSettingsForm />
          </section>

          <section className="panel" id="news" aria-labelledby="news-heading">
            <h2 className="panel-title">
              <span id="news-heading">News & filings</span>
              <StatusChip chip={ai} to="/status#ai" />
            </h2>
            <div id="ai">
              <AiSettingsForm />
            </div>
            <hr className="setting-divider" />
            <BlockedPublishers />
          </section>

          <section className="panel" id="account" aria-labelledby="account-heading">
            <h2 className="panel-title">
              <span id="account-heading">Account</span>
            </h2>
            <AccountRow />
            <hr className="setting-divider" />
            <PasswordSection />
          </section>
        </div>
      </div>
    </div>
  )
}

/** A section's health, as a pill that links to its card on Status. */
function StatusChip({ chip, to }: { chip: Chip; to: string }) {
  return (
    <Link to={to} className="state-pill panel-chip" data-state={chip.key}>
      {chip.label} · Status ›
    </Link>
  )
}

function AccountRow() {
  const me = useMe().data
  const logout = useLogout()
  const broker = useTrading212Status().data
  const username = me?.username ?? ''
  return (
    <div className="account-row">
      <span className="account-circle" aria-hidden="true">
        {username.charAt(0).toUpperCase()}
      </span>
      <div className="account-who">
        <p className="account-username">{username}</p>
        {broker?.configured && <p className="muted">Trading 212: {accountNames(broker)}</p>}
      </div>
      <button type="button" className="sign-out" onClick={() => logout.mutate()} disabled={logout.isPending}>
        Sign out
      </button>
    </div>
  )
}

/** The password form; on phones it's folded away under "Change password". */
function PasswordSection() {
  const phone = useMediaQuery(PHONE)
  if (phone) {
    return (
      <details className="password-details">
        <summary>Change password</summary>
        <ChangePasswordForm />
      </details>
    )
  }
  return (
    <>
      <h3 className="setting-subtitle">Change password</h3>
      <ChangePasswordForm />
    </>
  )
}

/** The section in view, found with an IntersectionObserver; the first until the page has scrolled. */
function useActiveSection(): string {
  const [active, setActive] = useState<string>(SECTIONS[0].id)
  const visible = useRef(new Set<string>())
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver(
      (entries) => {
        for (const e of entries) {
          if (e.isIntersecting) visible.current.add(e.target.id)
          else visible.current.delete(e.target.id)
        }
        // The topmost section that's showing.
        const first = SECTIONS.find((s) => visible.current.has(s.id))
        if (first) setActive(first.id)
      },
      { rootMargin: '-96px 0px -60% 0px' },
    )
    for (const s of SECTIONS) {
      const el = document.getElementById(s.id)
      if (el) observer.observe(el)
    }
    return () => observer.disconnect()
  }, [])
  return active
}
