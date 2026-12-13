import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { ApiError, apiSend, csrfHeader } from './client'

export interface Me {
  username: string
  /** Signed in with the default password: a real one must be chosen before anything else. */
  passwordChangeRequired: boolean
}

const ME = ['auth', 'me'] as const

/**
 * Who is logged in, or null without a session. This request
 * also gives the browser its XSRF-TOKEN cookie, which the login form needs.
 */
export function useMe() {
  const client = useQueryClient()
  // Any API call that gets 401 (e.g. the session expired) sends the user back to the login page.
  useEffect(() => {
    const onRequired = () => client.setQueryData(ME, null)
    window.addEventListener('auth:required', onRequired)
    return () => window.removeEventListener('auth:required', onRequired)
  }, [client])

  return useQuery({
    queryKey: ME,
    queryFn: async (): Promise<Me | null> => {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin', headers: { Accept: 'application/json' } })
      if (res.status === 401) return null
      if (!res.ok) throw new ApiError(res.status, 'Could not check login')
      return (await res.json()) as Me
    },
    staleTime: Infinity,
    retry: 1,
  })
}

export function useLogin() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ username, password }: { username: string; password: string }) => {
      const res = await fetch('/api/auth/login', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded', ...csrfHeader() },
        body: new URLSearchParams({ username, password }),
      })
      if (res.status === 429) throw new ApiError(429, 'Too many failed attempts. Try again in 15 minutes.')
      if (res.status === 401) throw new ApiError(401, 'Wrong username or password.')
      if (!res.ok) throw new ApiError(res.status, 'Login failed. Reload the page and try again.')
    },
    onSuccess: async () => {
      client.clear()
      await client.invalidateQueries({ queryKey: ME })
    },
  })
}

export function useChangePassword() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (change: { currentPassword: string; newPassword: string }) =>
      apiSend<Me>('POST', '/api/auth/password', change),
    // The server upgrades the session in place, so the app opens straight away.
    onSuccess: (me) => client.setQueryData(ME, me),
  })
}

export function useLogout() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => apiSend<void>('POST', '/api/auth/logout'),
    onSuccess: () => {
      client.clear()
      client.setQueryData(ME, null)
    },
  })
}
