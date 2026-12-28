/* oxlint-disable react/only-export-components */
import * as SecureStore from 'expo-secure-store'
import { type Href, router, useSegments } from 'expo-router'
import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react'
import { Platform } from 'react-native'

import { apiRequest, configureApiRefresh } from '@/features/api/client'
import type { AuthResponse, User } from '@/features/api/types'

import { restoreSession } from './restore-session'

const TOKEN_KEY = 'billet.access-token'
const REFRESH_TOKEN_KEY = 'billet.refresh-token'

type SessionContextValue = {
  token: string | null
  user: User | null
  ready: boolean
  login(identifier: string, password: string): Promise<void>
  register(input: { email: string; password: string; verificationToken: string }): Promise<void>
  socialLogin(
    provider: 'google' | 'apple',
    identityToken: string,
    displayName?: string,
  ): Promise<void>
  logout(): Promise<void>
  requestAccountDeletion(): Promise<string>
  deleteAccount(confirmationCode: string): Promise<void>
}

const SessionContext = createContext<SessionContextValue | null>(null)

type LogoutTask = (accessToken: string) => Promise<void>
const logoutTasks = new Set<LogoutTask>()
const LOGOUT_TASK_TIMEOUT_MS = 3000

/**
 * Runs `task` with the access token right before logout clears the session, for cleanup that
 * needs authentication (such as unregistering a push device). Failures never block logout.
 */
export function addLogoutTask(task: LogoutTask) {
  logoutTasks.add(task)
  return () => {
    logoutTasks.delete(task)
  }
}

async function runLogoutTasks(accessToken: string | null) {
  if (!accessToken || logoutTasks.size === 0) return
  const timeout = new Promise<void>((resolve) => setTimeout(resolve, LOGOUT_TASK_TIMEOUT_MS))
  await Promise.race([
    Promise.allSettled([...logoutTasks].map((task) => task(accessToken))),
    timeout,
  ])
}

async function loadToken() {
  if (Platform.OS === 'web') return globalThis.localStorage?.getItem(TOKEN_KEY) ?? null
  return SecureStore.getItemAsync(TOKEN_KEY)
}

async function saveToken(token: string | null) {
  if (Platform.OS === 'web') {
    if (token) globalThis.localStorage?.setItem(TOKEN_KEY, token)
    else globalThis.localStorage?.removeItem(TOKEN_KEY)
    return
  }
  if (token) await SecureStore.setItemAsync(TOKEN_KEY, token)
  else await SecureStore.deleteItemAsync(TOKEN_KEY)
}

async function loadRefreshToken() {
  if (Platform.OS === 'web') return globalThis.localStorage?.getItem(REFRESH_TOKEN_KEY) ?? null
  return SecureStore.getItemAsync(REFRESH_TOKEN_KEY)
}

async function saveRefreshToken(token: string | null) {
  if (Platform.OS === 'web') {
    if (token) globalThis.localStorage?.setItem(REFRESH_TOKEN_KEY, token)
    else globalThis.localStorage?.removeItem(REFRESH_TOKEN_KEY)
    return
  }
  if (token) await SecureStore.setItemAsync(REFRESH_TOKEN_KEY, token)
  else await SecureStore.deleteItemAsync(REFRESH_TOKEN_KEY)
}

export function SessionProvider({ children }: PropsWithChildren) {
  const [token, setToken] = useState<string | null>(null)
  const [user, setUser] = useState<User | null>(null)
  const [ready, setReady] = useState(false)

  const logout = useCallback(async () => {
    await runLogoutTasks(await loadToken())
    const refreshToken = await loadRefreshToken()
    if (refreshToken) {
      void apiRequest('/auth/logout', { method: 'POST', body: { refreshToken } }).catch(
        () => undefined,
      )
    }
    await saveToken(null)
    await saveRefreshToken(null)
    setToken(null)
    setUser(null)
  }, [])

  const requestAccountDeletion = useCallback(async () => {
    if (!token) throw new Error('Phiên đăng nhập đã hết hạn.')
    const { confirmationCode } = await apiRequest<{ confirmationCode: string }>(
      '/profile/deletion-request',
      { method: 'POST', token },
    )
    return confirmationCode
  }, [token])

  const deleteAccount = useCallback(
    async (confirmationCode: string) => {
      if (!token) throw new Error('Phiên đăng nhập đã hết hạn.')
      await apiRequest('/profile', { method: 'DELETE', token, body: { confirmationCode } })
      await saveToken(null)
      await saveRefreshToken(null)
      setToken(null)
      setUser(null)
    },
    [token],
  )

  useEffect(() => {
    void (async () => {
      const session = await restoreSession({
        loadToken,
        saveToken,
        loadRefreshToken,
        saveRefreshToken,
      })
      setToken(session.token)
      setUser(session.user)
      setReady(true)
    })()
  }, [])

  const acceptAuth = useCallback(async (response: AuthResponse) => {
    if (response.requiresMfa) throw new Error('Tài khoản cần xác thực hai bước, chưa được hỗ trợ.')
    if (!response.refreshToken) throw new Error('Máy chủ không trả về refresh token.')
    await saveToken(response.accessToken)
    await saveRefreshToken(response.refreshToken)
    setToken(response.accessToken)
    setUser(response.user)
  }, [])

  useEffect(() => {
    configureApiRefresh(async () => {
      const refreshToken = await loadRefreshToken()
      if (!refreshToken) return null
      try {
        const response = await apiRequest<AuthResponse>('/auth/refresh', {
          method: 'POST',
          body: { refreshToken },
        })
        await acceptAuth(response)
        return response.accessToken
      } catch {
        await saveToken(null)
        await saveRefreshToken(null)
        setToken(null)
        setUser(null)
        return null
      }
    })
    return () => configureApiRefresh(null)
  }, [acceptAuth])

  const login = useCallback(
    async (identifier: string, password: string) => {
      const response = await apiRequest<AuthResponse>('/auth/login', {
        method: 'POST',
        body: { identifier, password },
      })
      await acceptAuth(response)
    },
    [acceptAuth],
  )

  const register = useCallback(
    async (input: { email: string; password: string; verificationToken: string }) => {
      await acceptAuth(
        await apiRequest<AuthResponse>('/auth/register', {
          method: 'POST',
          body: {
            ...input,
            verificationToken: undefined,
            verificationTokens: [input.verificationToken],
          },
        }),
      )
    },
    [acceptAuth],
  )

  const socialLogin = useCallback(
    async (provider: 'google' | 'apple', identityToken: string, displayName?: string) => {
      await acceptAuth(
        await apiRequest<AuthResponse>('/auth/social', {
          method: 'POST',
          body: { provider, identityToken, displayName },
        }),
      )
    },
    [acceptAuth],
  )

  const value = useMemo(
    () => ({
      token,
      user,
      ready,
      login,
      register,
      socialLogin,
      logout,
      requestAccountDeletion,
      deleteAccount,
    }),
    [
      deleteAccount,
      login,
      logout,
      ready,
      register,
      requestAccountDeletion,
      socialLogin,
      token,
      user,
    ],
  )
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
}

export function SessionGuard({ children }: PropsWithChildren) {
  const { ready, token } = useSession()
  const segments = useSegments()
  const isAuthRoute = ['login', 'register', 'forgot-password'].includes(
    (segments[0] as string | undefined) ?? '',
  )

  useEffect(() => {
    if (!ready) return
    if (!token && !isAuthRoute) router.replace('/login' as Href)
    if (token && isAuthRoute) router.replace('/')
  }, [isAuthRoute, ready, token])

  if (!ready || (!token && !isAuthRoute) || (token && isAuthRoute)) return null
  return children
}

export function useSession() {
  const value = useContext(SessionContext)
  if (!value) throw new Error('useSession must be used inside SessionProvider')
  return value
}
