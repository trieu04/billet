export type PushPermission = 'granted' | 'denied' | 'undetermined' | 'unavailable'

export type OpenedNotification = {
  /** Stable identifier used to handle each opened notification once. */
  key: string
  data: Record<string, unknown>
  actionId: string | null
}

export type PushClient = {
  /** False on web, in Expo Go and in builds without Firebase configuration. */
  supported: boolean
  platform: 'android' | 'ios' | 'web'
  getPermission(): Promise<PushPermission>
  requestPermission(): Promise<PushPermission>
  getDeviceToken(): Promise<string | null>
  onTokenRefresh(listener: (token: string) => void): () => void
  /** Notifications the user opened, including the one that launched the app. */
  onNotificationOpened(listener: (notification: OpenedNotification) => void): () => void
  configurePresentation(): Promise<void>
  /** Shows messages received while the app is open; returns the unsubscribe function. */
  presentForegroundMessages(): () => void
}
