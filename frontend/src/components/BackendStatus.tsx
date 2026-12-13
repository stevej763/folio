import { useBackendHealth } from '../api/health'

export function BackendStatus() {
  const { data, isPending, isError } = useBackendHealth()
  if (isPending) return <span>Backend: checking…</span>
  if (isError) return <span>Backend: unreachable</span>
  return <span>Backend: {data.status}</span>
}
