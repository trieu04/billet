import { Feather } from '@expo/vector-icons'
import { useState } from 'react'
import { Modal, Platform, Pressable, StyleSheet, Text, View } from 'react-native'
import { SafeAreaView } from 'react-native-safe-area-context'

import { colors, fonts } from '@/features/ui/theme'

import { localDateKey, monthGrid } from '../search-model'

const WEEKDAYS = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN']

type Props = {
  visible: boolean
  initialFrom: string | null
  initialTo: string | null
  onCancel: () => void
  onDone: (from: string, to: string) => void
}

function formatDay(date: string) {
  const [year, month, day] = date.split('-')
  return `${Number(day)}/${Number(month)}/${year}`
}

/** Picks a local date range on a month grid: the first tap sets the start, the second the end. */
export function DateRangeSheet({ visible, initialFrom, initialTo, onCancel, onDone }: Props) {
  const [today] = useState(() => new Date())
  const [cursor, setCursor] = useState(() => {
    const base = initialTo ? new Date(`${initialTo}T00:00:00`) : today
    return { year: base.getFullYear(), month: base.getMonth() }
  })
  const [from, setFrom] = useState(initialFrom)
  const [to, setTo] = useState(initialTo)
  const todayKey = localDateKey(today)
  const [low, high] = from && to ? [from, to].sort() : [from, from]

  const pick = (date: string) => {
    if (!from || to) {
      setFrom(date)
      setTo(null)
    } else setTo(date)
  }
  const move = (delta: number) =>
    setCursor(({ year, month }) => {
      const next = new Date(year, month + delta, 1)
      return { year: next.getFullYear(), month: next.getMonth() }
    })

  return (
    <Modal
      animationType="slide"
      onRequestClose={onCancel}
      presentationStyle={Platform.OS === 'ios' ? 'formSheet' : 'fullScreen'}
      visible={visible}
    >
      <SafeAreaView style={styles.safe}>
        <View style={styles.header}>
          <Pressable accessibilityRole="button" hitSlop={8} onPress={onCancel}>
            <Text style={styles.headerLink}>Hủy</Text>
          </Pressable>
          <Text accessibilityRole="header" style={styles.title}>
            Chọn ngày
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityState={{ disabled: !from }}
            disabled={!from}
            hitSlop={8}
            onPress={() => from && onDone(low ?? from, high ?? from)}
          >
            <Text style={[styles.headerLink, styles.done, !from && styles.disabled]}>Xong</Text>
          </Pressable>
        </View>
        <Text accessibilityLiveRegion="polite" style={styles.summary}>
          {!from
            ? 'Chạm ngày bắt đầu'
            : !to
              ? `Từ ${formatDay(from)} · chạm ngày kết thúc`
              : `${formatDay(low ?? from)} – ${formatDay(high ?? from)}`}
        </Text>
        <View style={styles.monthRow}>
          <Pressable
            accessibilityLabel="Tháng trước"
            accessibilityRole="button"
            hitSlop={8}
            onPress={() => move(-1)}
            style={styles.monthButton}
          >
            <Feather color={colors.text} name="chevron-left" size={22} />
          </Pressable>
          <Text style={styles.monthLabel}>
            Tháng {cursor.month + 1}, {cursor.year}
          </Text>
          <Pressable
            accessibilityLabel="Tháng sau"
            accessibilityRole="button"
            hitSlop={8}
            onPress={() => move(1)}
            style={styles.monthButton}
          >
            <Feather color={colors.text} name="chevron-right" size={22} />
          </Pressable>
        </View>
        <View style={styles.grid}>
          {WEEKDAYS.map((day) => (
            <Text key={day} style={[styles.cell, styles.weekday]}>
              {day}
            </Text>
          ))}
          {monthGrid(cursor.year, cursor.month).map((date, index) => {
            if (!date) return <View key={`pad-${index}`} style={styles.cell} />
            const selected = date === low || date === high
            const inRange = low && high ? date > low && date < high : false
            return (
              <Pressable
                accessibilityLabel={formatDay(date)}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                key={date}
                onPress={() => pick(date)}
                style={[styles.cell, inRange && styles.inRange]}
              >
                <View style={[styles.day, selected && styles.daySelected]}>
                  <Text
                    style={[
                      styles.dayText,
                      date === todayKey && styles.today,
                      selected && styles.dayTextSelected,
                    ]}
                  >
                    {Number(date.slice(8))}
                  </Text>
                </View>
              </Pressable>
            )
          })}
        </View>
      </SafeAreaView>
    </Modal>
  )
}

const styles = StyleSheet.create({
  safe: { backgroundColor: colors.canvas, flex: 1, paddingHorizontal: 16 },
  header: {
    alignItems: 'center',
    flexDirection: 'row',
    justifyContent: 'space-between',
    minHeight: 52,
  },
  headerLink: { color: colors.link, fontFamily: fonts.medium, fontSize: 16 },
  done: { fontFamily: fonts.semibold },
  disabled: { opacity: 0.4 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 17 },
  summary: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 15,
    marginBottom: 12,
    textAlign: 'center',
  },
  monthRow: {
    alignItems: 'center',
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginBottom: 8,
  },
  monthButton: { alignItems: 'center', height: 44, justifyContent: 'center', width: 44 },
  monthLabel: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  grid: { flexDirection: 'row', flexWrap: 'wrap' },
  cell: {
    alignItems: 'center',
    height: 48,
    justifyContent: 'center',
    width: `${100 / 7}%`,
  },
  weekday: {
    color: colors.textSecondary,
    fontFamily: fonts.medium,
    fontSize: 13,
    height: 28,
    textAlign: 'center',
  },
  inRange: { backgroundColor: colors.peachSoft },
  day: { alignItems: 'center', borderRadius: 20, height: 40, justifyContent: 'center', width: 40 },
  daySelected: { backgroundColor: colors.text },
  dayText: { color: colors.text, fontFamily: fonts.regular, fontSize: 16 },
  today: { color: colors.link, fontFamily: fonts.bold },
  dayTextSelected: { color: colors.card, fontFamily: fonts.semibold },
})
