/* oxlint-disable react/set-state-in-effect */
import { useCallback, useEffect, useRef, useState } from 'react'

import { ApiError } from './client'
import { useSession } from '../auth/session'

export function useApiResource<T>(load: (token: string) => Promise<T>) {
  const { token, logout } = useSession()
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  // Only the newest request may settle state, so a slow earlier response never overwrites a newer one.
  const latestRequest = useRef(0)

  const refresh = useCallback(async () => {
    if (!token) return
    const request = ++latestRequest.current
    await Promise.resolve()
    setLoading(true)
    setError(null)
    try {
      const next = await load(token)
      if (request === latestRequest.current) setData(next)
    } catch (reason) {
      if (request !== latestRequest.current) return
      if (reason instanceof ApiError && reason.status === 401) await logout()
      else setError(reason instanceof Error ? reason.message : 'Không thể tải dữ liệu')
    } finally {
      if (request === latestRequest.current) setLoading(false)
    }
  }, [load, logout, token])

  useEffect(() => {
    void refresh()
  }, [refresh])

  return { data, error, loading, refresh, setData }
}
