import { Feather } from '@expo/vector-icons'
import { useState } from 'react'
import {
  type AccessibilityActionEvent,
  ActivityIndicator,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native'

import { majorToMinor, minorToMajor } from '@/features/api/money-input'
import {
  clearBudgetLimit,
  cycleLabel,
  cyclePreview,
  setBudgetLimit,
  setCycleStartDay,
  useBudgetOverview,
} from '@/features/budget'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'

import { BudgetAlertsSetting } from './budget-alerts-setting'
import { CategoryBudgetSection } from './category-budget-section'

const MIN_DAY = 1
const MAX_DAY = 28

/** Cài đặt › Ngân sách (F1): cycle start day, then the total limit for this cycle onwards. */
export function BudgetSettingsSection({ token }: { token: string | null }) {
  const overview = useBudgetOverview()
  const budget = overview.data?.budget
  const settings = overview.data?.settings
  const currency = settings?.defaultCurrency ?? budget?.currency ?? 'VND'
  // Drafts stay null until edited, so the stored values show without copying them into state.
  const [dayDraft, setDayDraft] = useState<number | null>(null)
  const [amountDraft, setAmountDraft] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<string | null>(null)

  const storedDay = settings?.budgetCycleStartDay ?? MIN_DAY
  const day = dayDraft ?? storedDay
  const amount =
    amountDraft ?? (budget?.limitMinor ? minorToMajor(budget.limitMinor, currency) : '')
  const limitMinor = majorToMinor(amount, currency)

  const run = async (action: () => Promise<string>) => {
    if (!token) return
    setBusy(true)
    setMessage(null)
    try {
      setMessage(await action())
    } catch (reason) {
      setMessage(reason instanceof Error ? reason.message : 'Không thể lưu thay đổi')
    } finally {
      setBusy(false)
    }
  }

  const saveDay = () =>
    run(async () => {
      await setCycleStartDay(token!, day)
      setDayDraft(null)
      // New bounds change the cycle in progress and what it has spent.
      await overview.refresh()
      return 'Đã đổi ngày bắt đầu kỳ'
    })

  const saveLimit = () =>
    run(async () => {
      if (!budget || !limitMinor) return 'Nhập hạn mức lớn hơn 0'
      const next = await setBudgetLimit(token!, budget.month, currency, limitMinor)
      overview.setData((current) => (current ? { ...current, budget: next } : current))
      setAmountDraft(null)
      return 'Đã lưu hạn mức'
    })

  const clearLimit = () =>
    run(async () => {
      if (!budget) return ''
      const next = await clearBudgetLimit(token!, budget.month, currency)
      overview.setData((current) => (current ? { ...current, budget: next } : current))
      setAmountDraft(null)
      return 'Đã bỏ hạn mức từ kỳ này'
    })

  if (!overview.data) {
    return overview.error ? (
      <Text style={styles.message}>{overview.error}</Text>
    ) : (
      <ActivityIndicator color={colors.link} />
    )
  }

  const step = (delta: number) => setDayDraft(Math.min(MAX_DAY, Math.max(MIN_DAY, day + delta)))

  return (
    <>
      <View style={styles.group}>
        <Text style={styles.label}>Tháng của tôi bắt đầu từ ngày</Text>
        <View
          accessibilityActions={[{ name: 'increment' }, { name: 'decrement' }]}
          accessibilityLabel="Ngày bắt đầu kỳ ngân sách"
          accessibilityRole="adjustable"
          accessibilityValue={{ max: MAX_DAY, min: MIN_DAY, now: day, text: `ngày ${day}` }}
          accessible
          onAccessibilityAction={(event: AccessibilityActionEvent) =>
            step(event.nativeEvent.actionName === 'increment' ? 1 : -1)
          }
          style={styles.stepper}
        >
          <StepButton disabled={day <= MIN_DAY} icon="minus" onPress={() => step(-1)} />
          <Text style={styles.day}>{day}</Text>
          <StepButton disabled={day >= MAX_DAY} icon="plus" onPress={() => step(1)} />
        </View>
        <Text style={styles.preview}>{cyclePreview(day)}</Text>
        <Text style={styles.hint}>
          Có hiệu lực từ kỳ đang diễn ra. Khoản chi và hạn mức đã lưu giữ nguyên; tổng đã chi của kỳ
          này tính lại theo biên mới.
        </Text>
        {day !== storedDay ? (
          <PrimaryButton disabled={busy} label="Lưu ngày bắt đầu" onPress={() => void saveDay()} />
        ) : null}
      </View>

      <View style={styles.group}>
        <Text style={styles.label}>Hạn mức tổng ({currency})</Text>
        <TextInput
          accessibilityLabel={`Hạn mức tổng ${currency}`}
          keyboardType="decimal-pad"
          onChangeText={setAmountDraft}
          placeholder="0"
          style={styles.input}
          textContentType="none"
          value={amount}
        />
        <Text style={styles.hint}>
          Áp dụng từ {budget ? cycleLabel(budget.cycle) : 'kỳ này'} trở đi, cho tới khi bạn đổi.
          Không chặn ghi khoản chi mới; số dư không chuyển sang kỳ sau.
        </Text>
        <PrimaryButton
          disabled={busy || !limitMinor || limitMinor === budget?.limitMinor}
          label={budget?.isSet ? 'Cập nhật hạn mức' : 'Đặt hạn mức'}
          onPress={() => void saveLimit()}
        />
        {budget?.isSet ? (
          <AnimatedPressable
            accessibilityHint="Từ kỳ này không còn hạn mức; các kỳ trước giữ nguyên"
            accessibilityRole="button"
            disabled={busy}
            onPress={() => void clearLimit()}
            style={styles.clear}
          >
            <Text style={styles.clearText}>Bỏ hạn mức</Text>
          </AnimatedPressable>
        ) : null}
      </View>
      {message ? <Text style={styles.message}>{message}</Text> : null}

      {budget ? (
        <CategoryBudgetSection
          budget={budget}
          currency={currency}
          onBudget={(next) =>
            overview.setData((current) => (current ? { ...current, budget: next } : current))
          }
          token={token}
        />
      ) : null}
      {settings ? (
        <BudgetAlertsSetting
          onSettings={(next) =>
            overview.setData((current) => (current ? { ...current, settings: next } : current))
          }
          settings={settings}
          token={token}
        />
      ) : null}
    </>
  )
}

function StepButton({
  disabled,
  icon,
  onPress,
}: {
  disabled: boolean
  icon: 'minus' | 'plus'
  onPress(): void
}) {
  return (
    <AnimatedPressable
      // The row itself is the adjustable control for screen readers.
      accessibilityElementsHidden
      disabled={disabled}
      importantForAccessibility="no-hide-descendants"
      onPress={onPress}
      style={[styles.stepButton, disabled && styles.disabled]}
    >
      <Feather color={colors.text} name={icon} size={18} />
    </AnimatedPressable>
  )
}

function PrimaryButton({
  disabled,
  label,
  onPress,
}: {
  disabled?: boolean
  label: string
  onPress(): void
}) {
  return (
    <AnimatedPressable
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled) }}
      disabled={disabled}
      onPress={onPress}
      style={[styles.primary, disabled && styles.disabled]}
    >
      <Text style={styles.primaryText}>{label}</Text>
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  clear: { alignItems: 'center', justifyContent: 'center', minHeight: 44 },
  clearText: { color: colors.linkStrong, fontFamily: fonts.semibold, fontSize: 15 },
  day: {
    color: colors.text,
    fontFamily: fonts.amount,
    fontSize: 28,
    minWidth: 48,
    textAlign: 'center',
  },
  disabled: { opacity: 0.45 },
  group: { backgroundColor: colors.card, borderRadius: 18, gap: 10, padding: 18 },
  hint: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13, lineHeight: 19 },
  input: {
    backgroundColor: colors.chip,
    borderRadius: 12,
    color: colors.text,
    fontFamily: fonts.medium,
    fontSize: 20,
    minHeight: 50,
    paddingHorizontal: 14,
  },
  label: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  message: {
    color: colors.textSecondary,
    fontFamily: fonts.medium,
    fontSize: 14,
    textAlign: 'center',
  },
  preview: { color: colors.text, fontFamily: fonts.medium, fontSize: 15 },
  primary: {
    alignItems: 'center',
    backgroundColor: colors.peach,
    borderRadius: 14,
    justifyContent: 'center',
    minHeight: 50,
    paddingHorizontal: 18,
  },
  primaryText: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  stepButton: {
    alignItems: 'center',
    backgroundColor: colors.chip,
    borderRadius: 22,
    height: 44,
    justifyContent: 'center',
    width: 44,
  },
  stepper: { alignItems: 'center', alignSelf: 'flex-start', flexDirection: 'row', gap: 12 },
})
