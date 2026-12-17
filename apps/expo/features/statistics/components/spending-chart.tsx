import { useEffect, useState } from 'react'
import {
  type AccessibilityActionEvent,
  Animated,
  Easing,
  type GestureResponderEvent,
  Platform,
  StyleSheet,
  Text,
  View,
} from 'react-native'
import Svg, { Line } from 'react-native-svg'

import { formatMoney } from '@/features/api/format'
import { cardShadow } from '@/features/ui/card'
import { useReducedMotion } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'
import { type ChartBucket, compactMoney } from '../screens/statistics-model'

const plotHeight = 136
const useNativeDriver = Platform.OS !== 'web'

type SpendingChartProps = {
  /** Average per bucket, drawn as a dashed guide; null hides it. */
  averageMinor: number | null
  /** Changes when a new data set arrives, replaying the grow-in. */
  animationKey: string
  buckets: ChartBucket[]
  currency: string
  onSelect: (key: string) => void
  selectedKey: string | null
}

/** Spending per day or month. Tap or drag across it to read a bucket; VoiceOver swipes up and down. */
export function SpendingChart({
  animationKey,
  averageMinor,
  buckets,
  currency,
  onSelect,
  selectedKey,
}: SpendingChartProps) {
  const [width, setWidth] = useState(0)
  const reducedMotion = useReducedMotion()
  const [progress] = useState(() => new Animated.Value(0))
  const maximum = Math.max(1, ...buckets.map((bucket) => bucket.amount))
  const selectable = buckets.filter((bucket) => !bucket.isFuture)
  const selected = buckets.find((bucket) => bucket.key === selectedKey) ?? null
  const dense = buckets.length > 12
  const gap = dense ? 3 : 8
  const average = averageMinor && averageMinor > 0 ? averageMinor : null
  const averageY = average ? plotHeight - (Math.min(average, maximum) / maximum) * plotHeight : 0

  useEffect(() => {
    if (reducedMotion) {
      progress.setValue(1)
      return
    }
    progress.setValue(0)
    const grow = Animated.timing(progress, {
      duration: 560,
      easing: Easing.out(Easing.cubic),
      toValue: 1,
      useNativeDriver,
    })
    grow.start()
    return () => grow.stop()
  }, [animationKey, progress, reducedMotion])

  const pick = (event: GestureResponderEvent) => {
    if (!width || !buckets.length) return
    const index = Math.min(
      buckets.length - 1,
      Math.max(0, Math.floor((event.nativeEvent.locationX / width) * buckets.length)),
    )
    const bucket = buckets[index]
    const target = bucket.isFuture ? selectable.at(-1) : bucket
    if (target && target.key !== selectedKey) onSelect(target.key)
  }

  const step = (direction: 1 | -1) => {
    const index = selectable.findIndex((bucket) => bucket.key === selectedKey)
    const next = selectable[Math.min(selectable.length - 1, Math.max(0, index + direction))]
    if (next) onSelect(next.key)
  }

  const readout = selected
    ? `${selected.label}: ${formatMoney(String(selected.amount), currency)}, ${selected.count} khoản`
    : 'Chưa chọn cột'

  return (
    <View style={[cardShadow, styles.card]}>
      <View style={styles.readout}>
        <Text maxFontSizeMultiplier={1.3} numberOfLines={1} style={styles.readoutLabel}>
          {selected?.label ?? ' '}
        </Text>
        <View style={styles.readoutRow}>
          <Text maxFontSizeMultiplier={1.3} numberOfLines={1} style={styles.readoutAmount}>
            {formatMoney(String(selected?.amount ?? 0), currency)}
          </Text>
          <Text maxFontSizeMultiplier={1.3} style={styles.readoutCount}>
            {selected?.count ? `${selected.count} khoản` : 'Không có khoản chi'}
          </Text>
        </View>
      </View>
      <View
        accessibilityActions={[{ name: 'increment' }, { name: 'decrement' }]}
        accessibilityHint="Vuốt lên hoặc xuống để xem từng cột"
        accessibilityLabel="Biểu đồ chi tiêu"
        accessibilityRole="adjustable"
        accessibilityValue={{ text: readout }}
        accessible
        onAccessibilityAction={(event: AccessibilityActionEvent) =>
          step(event.nativeEvent.actionName === 'increment' ? 1 : -1)
        }
        onLayout={(event) => setWidth(event.nativeEvent.layout.width)}
        onMoveShouldSetResponder={() => true}
        onResponderGrant={pick}
        onResponderMove={pick}
        onStartShouldSetResponder={() => true}
        pointerEvents="box-only"
        style={styles.plotArea}
      >
        <View style={styles.plot}>
          <View style={styles.baseline} />
          <View style={[styles.bars, { gap }]}>
            {buckets.map((bucket) => {
              const isSelected = bucket.key === selectedKey
              const height =
                bucket.amount > 0 ? Math.max(6, (bucket.amount / maximum) * plotHeight) : 4
              return (
                <View key={bucket.key} style={styles.column}>
                  <Animated.View
                    style={[
                      styles.bar,
                      {
                        borderRadius: dense ? 3 : 8,
                        height,
                        transform: [
                          {
                            translateY: progress.interpolate({
                              inputRange: [0, 1],
                              outputRange: [height, 0],
                            }),
                          },
                        ],
                      },
                      bucket.amount === 0 && styles.barEmpty,
                      bucket.isCurrent && styles.barToday,
                      isSelected && styles.barSelected,
                      bucket.isFuture && styles.barFuture,
                    ]}
                  />
                </View>
              )
            })}
          </View>
          {average && width ? (
            <View style={[styles.averageGuide, { top: averageY }]}>
              <Svg height={2} width={width}>
                <Line
                  stroke={colors.textSecondary}
                  strokeDasharray={[4, 4]}
                  strokeOpacity={0.45}
                  strokeWidth={1}
                  x1={0}
                  x2={width}
                  y1={1}
                  y2={1}
                />
              </Svg>
              <View style={[styles.averageTag, averageY < 18 && styles.averageTagBelow]}>
                <Text style={styles.averageText}>TB {compactMoney(average, currency)}</Text>
              </View>
            </View>
          ) : null}
        </View>
        <View style={[styles.axis, { gap }]}>
          {buckets.map((bucket) => (
            <View key={bucket.key} style={styles.axisCell}>
              {bucket.axisLabel ? (
                <Text
                  maxFontSizeMultiplier={1.2}
                  numberOfLines={1}
                  style={[
                    styles.axisText,
                    dense && styles.axisTextDense,
                    bucket.key === selectedKey && styles.axisTextSelected,
                  ]}
                >
                  {bucket.axisLabel}
                </Text>
              ) : null}
            </View>
          ))}
        </View>
      </View>
    </View>
  )
}

const styles = StyleSheet.create({
  averageGuide: { left: 0, position: 'absolute', right: 0 },
  averageTag: {
    backgroundColor: colors.card,
    borderRadius: 6,
    paddingHorizontal: 5,
    position: 'absolute',
    right: 0,
    top: -16,
  },
  averageTagBelow: { top: 4 },
  averageText: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 10 },
  axis: { flexDirection: 'row', height: 18, marginTop: 8 },
  axisCell: { alignItems: 'center', flex: 1, overflow: 'visible' },
  axisText: {
    color: colors.textSecondary,
    fontFamily: fonts.medium,
    fontSize: 11,
    textAlign: 'center',
    width: 28,
  },
  axisTextDense: { fontSize: 10 },
  axisTextSelected: { color: colors.text, fontFamily: fonts.semibold },
  bar: { backgroundColor: '#EADFCF', width: '100%' },
  barEmpty: { backgroundColor: colors.line },
  barFuture: { backgroundColor: colors.chip },
  barSelected: { backgroundColor: colors.peach },
  barToday: { backgroundColor: '#EBC9B6' },
  bars: { alignItems: 'flex-end', flexDirection: 'row', height: plotHeight },
  baseline: {
    backgroundColor: colors.line,
    bottom: 0,
    height: StyleSheet.hairlineWidth,
    left: 0,
    position: 'absolute',
    right: 0,
  },
  card: {
    borderRadius: 24,
    marginHorizontal: 16,
    paddingBottom: 14,
    paddingHorizontal: 18,
    paddingTop: 16,
  },
  column: { flex: 1, height: plotHeight, justifyContent: 'flex-end', overflow: 'hidden' },
  plot: { height: plotHeight },
  plotArea: { marginTop: 14 },
  readout: { gap: 2 },
  readoutAmount: {
    color: colors.text,
    flexShrink: 1,
    fontFamily: fonts.amount,
    fontSize: 22,
    letterSpacing: -0.4,
  },
  readoutCount: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  readoutLabel: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  readoutRow: { alignItems: 'baseline', flexDirection: 'row', gap: 10 },
})
