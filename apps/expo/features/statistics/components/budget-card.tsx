import { Feather } from '@expo/vector-icons'
import { StyleSheet, Text, View } from 'react-native'

import type { Budget } from '@/features/api/types'
import { spokenAmounts } from '@/features/ui/money-display'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { cardShadow } from '@/features/ui/card'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'
import { budgetStatus } from '../screens/statistics-model'

type BudgetCardProps = {
  budget: Budget
  /** Share of the month already elapsed, 0–1; null for a closed month. */
  elapsedShare: number | null
  daysLeft: number
  monthLabel: string
  onSetBudget: (() => void) | null
}

const fills = { ahead: '#F2CB70', on: '#9CCFB8', over: '#E99AA6' } as const

/** Monthly limit against spending, with today's pace marked on the track. */
export function BudgetCard({
  budget,
  daysLeft,
  elapsedShare,
  monthLabel,
  onSetBudget,
}: BudgetCardProps) {
  const { format } = useMoneyVisibility()
  if (!budget.isSet || !budget.limitMinor) {
    if (!onSetBudget) return null
    return (
      <View style={[cardShadow, styles.card, styles.empty]}>
        <View style={styles.emptyIcon}>
          <Feather color={colors.text} name="target" size={18} />
        </View>
        <View style={styles.emptyBody}>
          <Text style={styles.title}>Chưa đặt ngân sách</Text>
          <Text style={styles.hint}>Đặt hạn mức để theo dõi nhịp chi tiêu trong tháng.</Text>
        </View>
        <AnimatedPressable
          accessibilityLabel="Đặt ngân sách tháng này"
          accessibilityRole="button"
          onPress={onSetBudget}
          style={styles.action}
        >
          <Text style={styles.actionText}>Đặt</Text>
        </AnimatedPressable>
      </View>
    )
  }

  const status = budgetStatus(budget.spentMinor, budget.limitMinor, elapsedShare)
  const remaining = Number(budget.remainingMinor ?? 0)
  const message =
    remaining < 0
      ? `Vượt hạn mức ${format(String(-remaining), budget.currency)}`
      : elapsedShare !== null && daysLeft > 0
        ? `Còn ${format(String(remaining), budget.currency)} · ${daysLeft} ngày nữa`
        : `Còn dư ${format(String(remaining), budget.currency)}`
  // The same allowance as the journal's pace strip, fixed for the day (BR-16).
  const allowance = budget.today?.allowanceMinor
  const todayLine =
    allowance && Number(allowance) > 0
      ? `Hôm nay nên chi tối đa ${format(allowance, budget.currency)}`
      : null

  return (
    <View
      accessibilityLabel={spokenAmounts(
        `Ngân sách ${monthLabel}: đã chi ${format(budget.spentMinor, budget.currency)} trên ${format(budget.limitMinor, budget.currency)}. ${message}.${todayLine ? ` ${todayLine}.` : ''}`,
      )}
      accessible
      style={[cardShadow, styles.card]}
    >
      <View style={styles.heading}>
        <Text style={styles.title}>Ngân sách {monthLabel}</Text>
        <Text style={styles.percent}>{Math.round(status.ratio * 100)}%</Text>
      </View>
      <Text style={styles.amounts}>
        <Text style={styles.spent}>{format(budget.spentMinor, budget.currency)}</Text>
        {` / ${format(budget.limitMinor, budget.currency)}`}
      </Text>
      <View style={styles.track}>
        <View
          style={[
            styles.fill,
            { backgroundColor: fills[status.tone], width: `${Math.min(1, status.ratio) * 100}%` },
          ]}
        />
        {elapsedShare !== null ? (
          <View style={[styles.pace, { left: `${elapsedShare * 100}%` }]} />
        ) : null}
      </View>
      <View style={styles.footer}>
        {status.tone === 'over' ? (
          <Feather color={colors.linkStrong} name="alert-circle" size={14} />
        ) : null}
        <Text style={[styles.hint, status.tone === 'over' && styles.over]}>{message}</Text>
      </View>
      {todayLine ? <Text style={styles.today}>{todayLine}</Text> : null}
      {elapsedShare !== null && status.tone === 'ahead' ? (
        <Text style={styles.hint}>Đang chi nhanh hơn nhịp của tháng.</Text>
      ) : null}
    </View>
  )
}

const styles = StyleSheet.create({
  action: {
    alignItems: 'center',
    backgroundColor: colors.peach,
    borderRadius: 18,
    height: 36,
    justifyContent: 'center',
    minWidth: 56,
    paddingHorizontal: 14,
  },
  actionText: { color: '#3A1D0E', fontFamily: fonts.semibold, fontSize: 14 },
  amounts: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  card: { borderRadius: 24, gap: 10, marginHorizontal: 16, padding: 18 },
  empty: { alignItems: 'center', flexDirection: 'row', gap: 12 },
  emptyBody: { flex: 1, gap: 2 },
  emptyIcon: {
    alignItems: 'center',
    backgroundColor: colors.butter,
    borderRadius: 18,
    height: 36,
    justifyContent: 'center',
    width: 36,
  },
  fill: { borderRadius: 6, height: '100%' },
  footer: { alignItems: 'center', flexDirection: 'row', gap: 6 },
  heading: { alignItems: 'baseline', flexDirection: 'row', justifyContent: 'space-between' },
  hint: { color: colors.textSecondary, flexShrink: 1, fontFamily: fonts.regular, fontSize: 13 },
  over: { color: colors.linkStrong, fontFamily: fonts.medium },
  pace: {
    backgroundColor: colors.text,
    borderRadius: 1,
    height: 18,
    marginLeft: -1,
    position: 'absolute',
    top: -3,
    width: 2,
  },
  percent: { color: colors.text, fontFamily: fonts.semibold, fontSize: 14 },
  today: { color: colors.text, fontFamily: fonts.medium, fontSize: 13 },
  spent: { color: colors.text, fontFamily: fonts.amount, fontSize: 18 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  track: { backgroundColor: colors.chip, borderRadius: 6, height: 12 },
})
