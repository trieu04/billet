import Constants, { ExecutionEnvironment } from 'expo-constants'
import { Platform } from 'react-native'

import { CAPTURE_NOW_ACTION, JOURNAL_REMINDER_CATEGORY } from './notification-route'
import type { OpenedNotification, PushClient, PushPermission } from './push-client.types'

type FirebaseMessaging = typeof import('@react-native-firebase/messaging')
type ExpoNotifications = typeof import('expo-notifications')
type RemoteMessage = Parameters<Parameters<FirebaseMessaging['onMessage']>[1]>[0]

const platform = Platform.OS === 'ios' ? 'ios' : 'android'
// Native push modules are not linked in Expo Go or in builds without Firebase configuration.
const supported =
  Constants.executionEnvironment !== ExecutionEnvironment.StoreClient &&
  Constants.expoConfig?.extra?.pushEnabled === true

let firebase: FirebaseMessaging | null = null
let expoNotifications: ExpoNotifications | null = null

function messagingModule() {
  // oxlint-disable-next-line typescript/no-require-imports -- loaded only where the module is linked
  firebase ??= require('@react-native-firebase/messaging') as FirebaseMessaging
  return firebase
}

function notificationsModule() {
  // oxlint-disable-next-line typescript/no-require-imports -- loaded only where the module is linked
  expoNotifications ??= require('expo-notifications') as ExpoNotifications
  return expoNotifications
}

function toPermission(status: { granted: boolean; canAskAgain: boolean; status: string }) {
  if (status.granted) return 'granted' satisfies PushPermission
  if (status.status === 'undetermined' || status.canAskAgain) return 'undetermined'
  return 'denied'
}

function fromRemoteMessage(message: RemoteMessage): OpenedNotification {
  return {
    key: message.messageId ?? String(message.data?.notificationId ?? message.sentTime ?? ''),
    data: { ...message.data },
    actionId: null,
  }
}

function fromResponse(response: import('expo-notifications').NotificationResponse) {
  const { request } = response.notification
  const content = request.content.data ?? {}
  const trigger = request.trigger as { remoteMessage?: { data?: Record<string, unknown> } } | null
  const data = { ...trigger?.remoteMessage?.data, ...content }
  const key = String(data.notificationId ?? request.identifier)
  const actionId =
    response.actionIdentifier === notificationsModule().DEFAULT_ACTION_IDENTIFIER
      ? null
      : response.actionIdentifier
  return { key, data, actionId } satisfies OpenedNotification
}

export const pushClient: PushClient = supported
  ? {
      supported: true,
      platform,

      async getPermission() {
        return toPermission(await notificationsModule().getPermissionsAsync())
      },

      async requestPermission() {
        const status = await notificationsModule().requestPermissionsAsync()
        return toPermission(status)
      },

      async getDeviceToken() {
        const messaging = messagingModule()
        const instance = messaging.getMessaging()
        if (platform === 'ios') await messaging.registerDeviceForRemoteMessages(instance)
        return messaging.getToken(instance)
      },

      onTokenRefresh(listener) {
        const messaging = messagingModule()
        return messaging.onTokenRefresh(messaging.getMessaging(), listener)
      },

      onNotificationOpened(listener) {
        const messaging = messagingModule()
        const notifications = notificationsModule()
        const instance = messaging.getMessaging()
        let active = true
        const emit = (notification: OpenedNotification) => {
          if (active) listener(notification)
        }

        void messaging.getInitialNotification(instance).then((message) => {
          if (message) emit(fromRemoteMessage(message))
        })
        const lastResponse = notifications.getLastNotificationResponse()
        if (lastResponse) emit(fromResponse(lastResponse))

        const removeOpened = messaging.onNotificationOpenedApp(instance, (message) =>
          emit(fromRemoteMessage(message)),
        )
        const response = notifications.addNotificationResponseReceivedListener((value) =>
          emit(fromResponse(value)),
        )
        return () => {
          active = false
          removeOpened()
          response.remove()
        }
      },

      async configurePresentation() {
        const notifications = notificationsModule()
        notifications.setNotificationHandler({
          handleNotification: async () => ({
            shouldShowBanner: true,
            shouldShowList: true,
            shouldPlaySound: false,
            shouldSetBadge: false,
          }),
        })
        if (platform === 'android')
          await notifications.setNotificationChannelAsync('default', {
            name: 'Billet',
            importance: notifications.AndroidImportance.DEFAULT,
          })
        await notifications.setNotificationCategoryAsync(JOURNAL_REMINDER_CATEGORY, [
          {
            identifier: CAPTURE_NOW_ACTION,
            buttonTitle: 'Chụp ngay',
            options: { opensAppToForeground: true },
          },
        ])
      },

      presentForegroundMessages() {
        // iOS still hands foreground notifications to the expo-notifications handler, which
        // shows them already. Android Firebase hands them to JavaScript instead of the system
        // tray, so show them there as local notifications.
        if (platform !== 'android') return () => undefined
        const messaging = messagingModule()
        const notifications = notificationsModule()
        return messaging.onMessage(messaging.getMessaging(), async (message) => {
          if (!message.notification) return
          await notifications.scheduleNotificationAsync({
            content: {
              title: message.notification.title ?? 'Billet',
              body: message.notification.body ?? '',
              data: { ...message.data },
              categoryIdentifier:
                message.data?.type === 'journal.reminder' ? JOURNAL_REMINDER_CATEGORY : undefined,
            },
            trigger: null,
          })
        })
      },
    }
  : {
      supported: false,
      platform,
      getPermission: async () => 'unavailable',
      requestPermission: async () => 'unavailable',
      getDeviceToken: async () => null,
      onTokenRefresh: () => () => undefined,
      onNotificationOpened: () => () => undefined,
      configurePresentation: async () => undefined,
      presentForegroundMessages: () => () => undefined,
    }
