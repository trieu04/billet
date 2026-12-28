import type { PushClient } from './push-client.types'

/** Web has no push integration; native builds use push-client.native.ts. */
export const pushClient: PushClient = {
  supported: false,
  platform: 'web',
  getPermission: async () => 'unavailable',
  requestPermission: async () => 'unavailable',
  getDeviceToken: async () => null,
  onTokenRefresh: () => () => undefined,
  onNotificationOpened: () => () => undefined,
  configurePresentation: async () => undefined,
  presentForegroundMessages: () => () => undefined,
}
