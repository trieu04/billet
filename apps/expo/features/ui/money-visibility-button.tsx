import { Feather } from '@expo/vector-icons'
import { StyleSheet } from 'react-native'

import { useMoneyVisibility } from './money-visibility'
import { AnimatedPressable } from './motion'
import { colors } from './theme'

/** Header toggle that hides or shows amounts on this device (F7). */
export function MoneyVisibilityButton() {
  const { hidden, setHidden } = useMoneyVisibility()
  return (
    <AnimatedPressable
      accessibilityHint="Chỉ áp dụng trên máy này"
      accessibilityLabel="Ẩn số tiền"
      accessibilityRole="switch"
      accessibilityState={{ checked: hidden }}
      hitSlop={4}
      onPress={() => setHidden(!hidden)}
      pressedScale={0.92}
      style={styles.button}
    >
      <Feather color={colors.text} name={hidden ? 'eye-off' : 'eye'} size={19} />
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
