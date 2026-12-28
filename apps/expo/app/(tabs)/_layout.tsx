import { Tabs } from 'expo-router/js-tabs'
import { type Animated, Dimensions, Easing, StyleSheet, View } from 'react-native'

import { useIntroGate } from '@/features/onboarding'
import { AccountButton } from '@/features/profile/components/account-button'
import { SearchButton } from '@/features/search'
import { BottomTabBar } from '@/features/ui/bottom-tab-bar'
import { MoneyVisibilityButton } from '@/features/ui/money-visibility-button'
import { TabHeader } from '@/features/ui/tab-header'
import { tabRoutes } from '@/features/ui/tab-routes'
import { colors } from '@/features/ui/theme'

// Both scenes travel the full screen width together: the outgoing one leaves as the incoming one arrives.
const slideTransition = {
  sceneStyleInterpolator: ({ current }: { current: { progress: Animated.Value } }) => ({
    sceneStyle: {
      transform: [
        {
          translateX: current.progress.interpolate({
            inputRange: [-1, 0, 1],
            outputRange: [-Dimensions.get('window').width, 0, Dimensions.get('window').width],
          }),
        },
      ],
    },
  }),
  transitionSpec: {
    animation: 'timing' as const,
    config: { duration: 300, easing: Easing.out(Easing.cubic) },
  },
}

export default function TabsLayout() {
  // First-run introduction opens over the tabs once per new account (F5).
  useIntroGate()
  return (
    <Tabs
      screenOptions={{
        animation: 'shift',
        headerShown: false,
        sceneStyle: { backgroundColor: colors.canvas },
        ...slideTransition,
      }}
      // The header lives here, outside the scenes, so only the content slides beneath it.
      tabBar={({ state }) => {
        const active = tabRoutes[state.index]?.key ?? 'journal'
        return (
          <>
            <TabHeader
              action={
                <View style={styles.actions}>
                  {/* Search finds expenses from the journal and the calendar board; the eye
                      hides amounts on Statistics, where they are the whole screen. */}
                  {active === 'statistics' ? <MoneyVisibilityButton /> : <SearchButton />}
                  <AccountButton />
                </View>
              }
              active={active}
            />
            <BottomTabBar active={active} />
          </>
        )
      }}
    >
      <Tabs.Screen name="calendar" />
      <Tabs.Screen name="index" />
      <Tabs.Screen name="statistics" />
    </Tabs>
  )
}

const styles = StyleSheet.create({
  actions: { alignItems: 'center', flexDirection: 'row', gap: 10 },
})
