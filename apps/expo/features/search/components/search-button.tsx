import { Feather } from '@expo/vector-icons'
import { type Href, router } from 'expo-router'
import { StyleSheet } from 'react-native'

import { AnimatedPressable } from '@/features/ui/motion'
import { colors } from '@/features/ui/theme'

/** Header button that opens expense search. */
export function SearchButton() {
  return (
    <AnimatedPressable
      accessibilityHint="Tìm và lọc khoản chi"
      accessibilityLabel="Tìm kiếm"
      accessibilityRole="button"
      hitSlop={4}
      onPress={() => router.push('/search' as Href)}
      pressedScale={0.92}
      style={styles.button}
    >
      <Feather color={colors.text} name="search" size={19} />
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  button: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 20,
    height: 40,
    justifyContent: 'center',
    shadowColor: '#5A3C1E',
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.18,
    shadowRadius: 3,
    width: 40,
  },
})
