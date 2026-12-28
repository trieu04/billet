/* oxlint-disable react/only-export-components */
import { router, useRootNavigationState } from 'expo-router'
import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react'
import { AppState } from 'react-native'

import { apiRequest } from '@/features/api/client'
import { addLogoutTask, useSession } from '@/features/auth/session'

import { type NotificationRoute, routeFromNotificationData } from './notification-route'
import { pushClient } from './push-client'
import type { PushPermission } from './push-client.types'

type PushContextValue = {
  supported: boolean
  permission: PushPermission
  /**
   * Asks for notification permission at a moment the user chose (turning on reminders, for
   * example) and registers this device when it is granted.
   */
  requestPermissionInContext(): Promise<PushPermission>
}

const PushContext = createContext<PushContextValue | null>(null)

export function PushNotificationsProvider({ children }: PropsWithChildren) {
  const { token } = useSession()
  const [permission, setPermission] = useState<PushPermission>(
    pushClient.supported ? 'undetermined' : 'unavailable',
  )
  const pendingRoute = useRef<NotificationRoute | null>(null)
  const registeredToken = useRef<string | null>(null)
  const handled = useRef(new Set<string>())
  const navigationReady = Boolean(useRootNavigationState()?.key)
  const navigationReadyRef = useRef(navigationReady)

  const register = useCallback(
    async (deviceToken?: string) => {
      if (!token) return
      const value = deviceToken ?? (await pushClient.getDeviceToken())
      if (!value || value === registeredToken.current) return
      await apiRequest('/notifications/devices', {
        method: 'POST',
        token,
        body: { token: value, platform: pushClient.platform },
      })
      registeredToken.current = value
    },
    [token],
  )

  const refresh = useCallback(async () => {
    if (!pushClient.supported) return
    const current = await pushClient.getPermission()
    setPermission(current)
    if (current === 'granted') await register()
  }, [register])

  useEffect(() => {
    if (!pushClient.supported) return
    void pushClient.configurePresentation().catch((error: unknown) => {
      if (__DEV__) console.warn('Push presentation setup failed', error)
    })
    const removeForeground = pushClient.presentForegroundMessages()
    const removeOpened = pushClient.onNotificationOpened((notification) => {
      if (handled.current.has(notification.key)) return
      handled.current.add(notification.key)
      const route = routeFromNotificationData(notification.data, notification.actionId)
      if (!route) return
      // A notification that launched the app can arrive before the navigator is mounted.
      if (navigationReadyRef.current) router.push(route)
      else pendingRoute.current = route
    })
    return () => {
      removeForeground()
      removeOpened()
    }
  }, [])

  useEffect(() => {
    navigationReadyRef.current = navigationReady
    if (!navigationReady || !pendingRoute.current) return
    router.push(pendingRoute.current)
    pendingRoute.current = null
  }, [navigationReady])

  useEffect(() => {
    if (!token || !pushClient.supported) return
    // Permission is read from the operating system; state is set after that call resolves.
    // oxlint-disable-next-line react/set-state-in-effect
    void refresh().catch(() => undefined)
    const removeRefresh = pushClient.onTokenRefresh((value) => {
      void register(value).catch(() => undefined)
    })
    // Permission may change in system settings while the app is in the background.
    const appState = AppState.addEventListener('change', (state) => {
      if (state === 'active') void refresh().catch(() => undefined)
    })
    return () => {
      removeRefresh()
      appState.remove()
    }
  }, [refresh, register, token])

  useEffect(
    () =>
      addLogoutTask(async (accessToken) => {
        const value = registeredToken.current
        if (!value) return
        registeredToken.current = null
        await apiRequest('/notifications/devices', {
          method: 'DELETE',
          token: accessToken,
          body: { token: value },
        })
      }),
    [],
  )

  const requestPermissionInContext = useCallback(async () => {
    if (!pushClient.supported) return 'unavailable' satisfies PushPermission
    let current = await pushClient.getPermission()
    if (current === 'undetermined') current = await pushClient.requestPermission()
    setPermission(current)
    if (current === 'granted') await register().catch(() => undefined)
    return current
  }, [register])

  const value = useMemo(
    () => ({ supported: pushClient.supported, permission, requestPermissionInContext }),
    [permission, requestPermissionInContext],
  )
  return <PushContext.Provider value={value}>{children}</PushContext.Provider>
}

export function usePushNotifications() {
  const value = useContext(PushContext)
  if (!value) throw new Error('usePushNotifications must be used inside PushNotificationsProvider')
  return value
}
