import { useQuery } from '@tanstack/react-query'
import { apiGet } from './client'

export interface Health {
  status: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN'
}

export function useBackendHealth() {
  return useQuery({
    queryKey: ['health'],
    queryFn: () => apiGet<Health>('/actuator/health'),
    refetchInterval: 30_000,
  })
}
