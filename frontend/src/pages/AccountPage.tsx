import { useMe } from '../api/auth'
import { ChangePasswordForm } from '../components/ChangePasswordForm'

export function AccountPage() {
  const me = useMe()
  return (
    <div className="account-page">
      <h1>Account</h1>
      <p>Signed in as {me.data?.username}.</p>
      <h2>Change password</h2>
      <ChangePasswordForm />
    </div>
  )
}
