import { Stack } from 'expo-router'
import { StatusBar } from 'expo-status-bar'
import {
  Inter_400Regular,
  Inter_500Medium,
  Inter_600SemiBold,
  Inter_700Bold,
  useFonts as useInterFonts,
} from '@expo-google-fonts/inter'
import { Nunito_800ExtraBold, useFonts as useNunitoFonts } from '@expo-google-fonts/nunito'

import { SessionGuard, SessionProvider } from '@/features/auth/session'
import { CaptureFlowProvider } from '@/features/expense'
import { PushNotificationsProvider } from '@/features/notifications'
import { BiometricLockProvider } from '@/features/settings/biometric-lock'
import { AppearanceSync } from '@/features/settings/appearance-sync'
import { ShareInboxProvider } from '@/features/share'
import { SuggestionProvider } from '@/features/suggestion'
import { MoneyVisibilityProvider } from '@/features/ui/money-visibility'

export default function RootLayout() {
  const [interLoaded] = useInterFonts({
    Inter_400Regular,
    Inter_500Medium,
    Inter_600SemiBold,
    Inter_700Bold,
  })
  const [nunitoLoaded] = useNunitoFonts({ Nunito_800ExtraBold })

  if (!interLoaded || !nunitoLoaded) return null

  return (
    <MoneyVisibilityProvider>
      <SessionProvider>
        <ShareInboxProvider>
          <SuggestionProvider>
            <SessionGuard>
              <PushNotificationsProvider>
                <BiometricLockProvider>
                  <AppearanceSync />
                  <CaptureFlowProvider>
                    <Stack screenOptions={{ headerShown: false, animation: 'fade' }}>
                      <Stack.Screen name="(tabs)" options={{ animation: 'none' }} />
                      <Stack.Screen
                        name="intro"
                        options={{ animation: 'fade', gestureEnabled: false }}
                      />
                      <Stack.Screen name="capture" options={{ animation: 'slide_from_bottom' }} />
                      <Stack.Screen name="review" options={{ animation: 'none' }} />
                      <Stack.Screen name="expense" options={{ animation: 'slide_from_right' }} />
                      <Stack.Screen name="search" options={{ animation: 'slide_from_right' }} />
                      <Stack.Screen name="profile" options={{ animation: 'slide_from_right' }} />
                      <Stack.Screen
                        name="suggestions"
                        options={{ animation: 'slide_from_right' }}
                      />
                      <Stack.Screen
                        name="settings"
                        options={{
                          animation: 'slide_from_bottom',
                          presentation: 'formSheet',
                          sheetAllowedDetents: [0.55, 0.9],
                          sheetCornerRadius: 28,
                          sheetGrabberVisible: true,
                        }}
                      />
                    </Stack>
                    <StatusBar style="auto" />
                  </CaptureFlowProvider>
                </BiometricLockProvider>
              </PushNotificationsProvider>
            </SessionGuard>
          </SuggestionProvider>
        </ShareInboxProvider>
      </SessionProvider>
    </MoneyVisibilityProvider>
  )
}
