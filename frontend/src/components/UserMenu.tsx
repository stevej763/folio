import { Link } from 'react-router'
import { useLogout, useMe } from '../api/auth'

export function UserMenu() {
  const me = useMe()
  const logout = useLogout()
  if (!me.data) return null
  return (
    <span className="user-menu">
      <Link to="/account">{me.data.username}</Link>{' '}
      <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending}>
        Sign out
      </button>
    </span>
  )
}
