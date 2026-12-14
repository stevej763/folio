import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <div className="not-found">
      <span className="code" aria-hidden="true">
        404
      </span>
      <h1>Page not found.</h1>
      <p className="muted">
        That address isn’t part of the app. The company may have been removed from your watchlist.
      </p>
      <Link to="/">Back to the dashboard</Link>
    </div>
  )
}
