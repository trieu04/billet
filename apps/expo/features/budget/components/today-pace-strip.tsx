import { Feather } from '@expo/vector-icons'
import { type Href, router } from 'expo-router'
import { StyleSheet, Text, View } from 'react-native'
import Svg, { Circle } from 'react-native-svg'

import type { Budget } from '@/features/api/types'
import { cardShadow } from '@/features/ui/card'
import { spokenAmounts } from '@/features/ui/money-display'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'

import { type PaceTone, paceStrip, paceStripText } from '../budget-model'

const RING = 34
const STROKE = 4
const tones: Record<PaceTone, string> = {
  within: colors.sage,
  near: colors.butter,
  over: colors.peach,
  overBudget: colors.peach,
}
// The pale fills alone are too light for the ring on the card; these keep each hue legible.
const ringColors: Record<PaceTone, string> = {
  within: '#7FAE86',
  near: '#E2B84A',
  over: '#E07F55',
  overBudget: '#E07F55',
}

/** "Nhịp hôm nay" (F2): today's spending against the daily allowance of the cycle in progress. */
export function TodayPaceStrip({ budget }: { budget: Budget | null | undefined }) {
  const { format } = useMoneyVisibility()
  const strip = paceStrip(budget)
  if (!strip || !budget) return null
  const text = paceStripText(strip, (amount) => format(amount, budget.currency))
  const radius = (RING - STROKE) / 2
  const length = 2 * Math.PI * radius
  const warning = strip.tone === 'over' || strip.tone === 'overBudget'

  return (
    <AnimatedPressable
      accessibilityHint="Mở thống kê kỳ này"
      accessibilityLabel={spokenAmounts(text.spoken)}
      accessibilityRole="button"
      onPress={() =>
        router.navigate({
          params: { date: budget.today?.date ?? '', period: 'month' },
          pathname: '/statistics',
        } as Href)
      }
      style={[cardShadow, styles.strip, warning && { borderColor: tones[strip.tone] }]}
    >
      <Svg height={RING} width={RING}>
        <Circle
          cx={RING / 2}
          cy={RING / 2}
          fill="none"
          r={radius}
          stroke={colors.line}
          strokeWidth={STROKE}
        />
        <Circle
          cx={RING / 2}
          cy={RING / 2}
          fill="none"
          r={radius}
          rotation={-90}
          origin={`${RING / 2}, ${RING / 2}`}
          stroke={ringColors[strip.tone]}
          strokeDasharray={`${length} ${length}`}
          strokeDashoffset={length * (1 - strip.progress)}
          strokeLinecap="round"
          strokeWidth={STROKE}
        />
      </Svg>
      <View style={styles.copy}>
        <Text numberOfLines={1} style={styles.title}>
          {text.title}
        </Text>
        <Text numberOfLines={1} style={[styles.detail, warning && styles.detailWarning]}>
          {text.detail}
        </Text>
      </View>
      <Feather color={colors.textSecondary} name="chevron-right" size={18} />
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  copy: { flex: 1, gap: 2, minWidth: 0 },
  detail: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13 },
  detailWarning: { color: colors.linkStrong, fontFamily: fonts.medium },
  strip: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderColor: 'transparent',
    borderRadius: 18,
    borderWidth: 1,
    flexDirection: 'row',
    gap: 12,
    marginHorizontal: 16,
    marginTop: 8,
    minHeight: 56,
    paddingHorizontal: 14,
    paddingVertical: 10,
  },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
})
