import { type StyleProp, Text, type TextStyle } from 'react-native'

import { moneyDisplay } from './money-display'
import { useMoneyVisibility } from './money-visibility'

type MoneyProps = {
  amountMinor: string
  currency?: string
  style?: StyleProp<TextStyle>
  numberOfLines?: number
}

/** An amount that turns into "•••" when amounts are hidden on this device (F7). */
export function Money({ amountMinor, currency = 'VND', style, numberOfLines }: MoneyProps) {
  const { hidden } = useMoneyVisibility()
  const display = moneyDisplay(amountMinor, currency, hidden)
  return (
    <Text
      accessibilityLabel={display.accessibilityLabel}
      numberOfLines={numberOfLines}
      style={style}
    >
      {display.text}
    </Text>
  )
}
