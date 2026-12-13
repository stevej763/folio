import { Link } from 'react-router'
import { useLogout, useMe } from '../api/auth'

export function UserMenu() {
  const me = useMe()
  const logout = useLogout()
  if (!me.data) return null
  return (
    <div className="user-menu">
      <Link to="/account" className="user-name">
        {me.data.username}
      </Link>
      <button type="button" className="button-quiet" onClick={() => logout.mutate()} disabled={logout.isPending}>
        Sign out
      </button>
    </div>
  )
}
