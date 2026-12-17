import { useState } from 'react'
import { Link, useLocation } from 'react-router'
import { useLogout, useMe } from '../api/auth'
import { useDisclosure } from '../hooks/useDisclosure'

/** The signed-in user's initial and name, opening a menu with Settings and Sign out. */
export function UserMenu() {
  const me = useMe()
  const logout = useLogout()
  const menu = useDisclosure<HTMLButtonElement, HTMLDivElement>()
  const location = useLocation()
  const [path, setPath] = useState(location.pathname)
  if (path !== location.pathname) {
    setPath(location.pathname)
    if (menu.open) menu.close()
  }
  if (!me.data) return null
  const { username } = me.data
  return (
    <div className="user-menu">
      <button type="button" className="account-button" aria-label="Account menu" {...menu.buttonProps}>
        <span className="account-initial" aria-hidden="true">
          {username.charAt(0).toUpperCase()}
        </span>
        <span className="account-name">{username}</span>
        <svg className="account-chevron" viewBox="0 0 12 12" aria-hidden="true">
          <path d="M3 4.5l3 3 3-3" />
        </svg>
      </button>
      {menu.open && (
        <div className="account-dropdown" {...menu.panelProps}>
          <Link to="/settings" onClick={menu.close}>
            Settings
          </Link>
          <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending}>
            Sign out
          </button>
        </div>
      )}
    </div>
  )
}
