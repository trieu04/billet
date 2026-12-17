import { Feather } from '@expo/vector-icons'
import { StyleSheet, Text, View } from 'react-native'

import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'
import { statisticsPeriods, type StatisticsPeriod } from '../screens/statistics-model'

type PeriodSwitcherProps = {
  caption: string
  canGoForward: boolean
  onBack: () => void
  onForward: () => void
  onPeriodChange: (period: StatisticsPeriod) => void
  onReset: () => void
  period: StatisticsPeriod
  title: string
}

/** Week/month/year tabs over a stepper that walks back through past periods. */
export function PeriodSwitcher({
  caption,
  canGoForward,
  onBack,
  onForward,
  onPeriodChange,
  onReset,
  period,
  title,
}: PeriodSwitcherProps) {
  const currentLabel = statisticsPeriods.find((item) => item.key === period)?.label ?? ''

  return (
    <View style={styles.root}>
      <View accessibilityRole="tablist" style={styles.tabs}>
        {statisticsPeriods.map((item) => {
          const selected = item.key === period
          return (
            <AnimatedPressable
              accessibilityRole="tab"
              accessibilityState={{ selected }}
              key={item.key}
              onPress={() => onPeriodChange(item.key)}
              pressedScale={0.96}
              style={[styles.tab, selected && styles.tabSelected]}
            >
              <Text style={[styles.tabText, selected && styles.tabTextSelected]}>{item.label}</Text>
            </AnimatedPressable>
          )
        })}
      </View>
      <View style={styles.stepper}>
        <StepButton icon="chevron-left" label={`${currentLabel} trước`} onPress={onBack} />
        <View style={styles.titleBlock}>
          <Text
            accessibilityLiveRegion="polite"
            maxFontSizeMultiplier={1.3}
            numberOfLines={1}
            style={styles.title}
          >
            {title}
          </Text>
          <View style={styles.captionRow}>
            <Text maxFontSizeMultiplier={1.3} style={styles.caption}>
              {caption}
            </Text>
            {canGoForward ? (
              <AnimatedPressable
                accessibilityLabel={`Về ${currentLabel.toLowerCase()} hiện tại`}
                accessibilityRole="button"
                hitSlop={10}
                onPress={onReset}
                pressedScale={0.94}
                style={styles.reset}
              >
                <Feather color={colors.linkStrong} name="rotate-ccw" size={11} />
                <Text style={styles.resetText}>Hiện tại</Text>
              </AnimatedPressable>
            ) : null}
          </View>
        </View>
        <StepButton
          disabled={!canGoForward}
          icon="chevron-right"
          label={`${currentLabel} sau`}
          onPress={onForward}
        />
      </View>
    </View>
  )
}

function StepButton({
  disabled,
  icon,
  label,
  onPress,
}: {
  disabled?: boolean
  icon: 'chevron-left' | 'chevron-right'
  label: string
  onPress: () => void
}) {
  return (
    <AnimatedPressable
      accessibilityLabel={label}
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled) }}
      disabled={disabled}
      onPress={onPress}
      pressedScale={0.9}
      style={styles.step}
    >
      <Feather color={colors.text} name={icon} size={20} />
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  caption: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  captionRow: { alignItems: 'center', flexDirection: 'row', gap: 8, minHeight: 20 },
  reset: {
    alignItems: 'center',
    backgroundColor: colors.peachSoft,
    borderRadius: 10,
    flexDirection: 'row',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 2,
  },
  resetText: { color: colors.linkStrong, fontFamily: fonts.semibold, fontSize: 12 },
  root: { gap: 14, marginHorizontal: 16 },
  step: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderColor: colors.line,
    borderRadius: 22,
    borderWidth: StyleSheet.hairlineWidth,
    height: 44,
    justifyContent: 'center',
    width: 44,
  },
  stepper: { alignItems: 'center', flexDirection: 'row', gap: 12 },
  tab: { alignItems: 'center', borderRadius: 10, flex: 1, height: 36, justifyContent: 'center' },
  tabSelected: {
    backgroundColor: colors.card,
    shadowColor: '#5A3C1E',
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.12,
    shadowRadius: 3,
  },
  tabText: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  tabTextSelected: { color: colors.text, fontFamily: fonts.semibold },
  tabs: {
    backgroundColor: '#EAE3D8',
    borderRadius: 12,
    flexDirection: 'row',
    height: 40,
    padding: 2,
  },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 17, letterSpacing: -0.3 },
  titleBlock: { alignItems: 'center', flex: 1, gap: 2 },
})
