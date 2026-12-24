import * as SecureStore from 'expo-secure-store'
import { Platform } from 'react-native'

/** Per-account flags kept on this device only (F5). */
export type OnboardingFlag = 'introDone' | 'checklistCelebrated' | 'budgetInviteClosedAt'

const key = (flag: OnboardingFlag, userId: string) => `billet.onboarding.${flag}.${userId}`

export async function readOnboardingFlag(flag: OnboardingFlag, userId: string) {
  try {
    if (Platform.OS === 'web') return globalThis.localStorage?.getItem(key(flag, userId)) ?? null
    return await SecureStore.getItemAsync(key(flag, userId))
  } catch {
    return null
  }
}

export async function writeOnboardingFlag(flag: OnboardingFlag, userId: string, value: string) {
  try {
    if (Platform.OS === 'web') {
      globalThis.localStorage?.setItem(key(flag, userId), value)
      return
    }
    await SecureStore.setItemAsync(key(flag, userId), value)
  } catch {
    // A lost local flag only means the intro or celebration may show once more.
  }
}
