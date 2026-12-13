import { useLogout, useMe } from '../api/auth'

export function UserMenu() {
  const me = useMe()
  const logout = useLogout()
  if (!me.data?.authEnabled) return null
  return (
    <span className="user-menu">
      {me.data.username}{' '}
      <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending}>
        Sign out
      </button>
    </span>
  )
}
