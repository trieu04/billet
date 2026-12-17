import { Feather } from '@expo/vector-icons'
import { useState } from 'react'
import { StyleSheet, Text, View } from 'react-native'

import { formatMoney } from '@/features/api/format'
import type { Category, SpendingReport } from '@/features/api/types'
import { categoryColors, categoryIcon } from '@/features/category/category-options'
import { cardShadow } from '@/features/ui/card'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'
import { sharePercent } from '../screens/statistics-model'

const collapsedCount = 5

type CategoryBreakdownProps = {
  categories: SpendingReport['categories']
  catalog: Category[] | null
  currency: string
}

/** Where the money went: one stacked bar, then each category ranked by amount. */
export function CategoryBreakdown({ catalog, categories, currency }: CategoryBreakdownProps) {
  const [expanded, setExpanded] = useState(false)
  const byId = new Map(catalog?.map((category) => [category.id, category]) ?? [])
  const rows = categories.map((item, index) => {
    const meta = byId.get(item.categoryId)
    return {
      ...item,
      color: meta?.color ?? categoryColors[index % categoryColors.length],
      icon: categoryIcon(meta?.icon ?? ''),
      percent: sharePercent(item.sharePercent),
    }
  })
  const top = Math.max(1, Number(rows[0]?.totalMinor ?? 1))
  const visible = expanded ? rows : rows.slice(0, collapsedCount)

  return (
    <View style={[cardShadow, styles.card]}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Theo danh mục
        </Text>
        <Text style={styles.subtitle}>{rows.length} danh mục</Text>
      </View>
      <View
        accessibilityElementsHidden
        importantForAccessibility="no-hide-descendants"
        style={styles.stack}
      >
        {rows.map((row) => (
          <View
            key={row.categoryId}
            style={[styles.segment, { backgroundColor: row.color, flex: Math.max(row.percent, 1) }]}
          />
        ))}
      </View>
      <View style={styles.list}>
        {visible.map((row) => (
          <View
            accessibilityLabel={`${row.name}: ${formatMoney(row.totalMinor, currency)}, ${row.percent}%, ${row.count} khoản`}
            accessible
            key={row.categoryId}
            style={styles.row}
          >
            <View style={[styles.icon, { backgroundColor: row.color }]}>
              <Feather color={colors.text} name={row.icon} size={17} />
            </View>
            <View style={styles.rowBody}>
              <View style={styles.rowLine}>
                <Text numberOfLines={1} style={styles.name}>
                  {row.name}
                </Text>
                <Text style={styles.amount}>{formatMoney(row.totalMinor, currency)}</Text>
              </View>
              <View style={styles.rowLine}>
                <View style={styles.track}>
                  <View
                    style={[
                      styles.fill,
                      {
                        backgroundColor: row.color,
                        width: `${Math.max(3, (Number(row.totalMinor) / top) * 100)}%`,
                      },
                    ]}
                  />
                </View>
                <Text style={styles.meta}>
                  {row.percent}% · {row.count} khoản
                </Text>
              </View>
            </View>
          </View>
        ))}
      </View>
      {rows.length > collapsedCount ? (
        <AnimatedPressable
          accessibilityRole="button"
          accessibilityState={{ expanded }}
          onPress={() => setExpanded((value) => !value)}
          pressedScale={0.97}
          style={styles.more}
        >
          <Text style={styles.moreText}>
            {expanded ? 'Thu gọn' : `Xem tất cả ${rows.length} danh mục`}
          </Text>
          <Feather color={colors.link} name={expanded ? 'chevron-up' : 'chevron-down'} size={16} />
        </AnimatedPressable>
      ) : null}
    </View>
  )
}

const styles = StyleSheet.create({
  amount: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  card: { borderRadius: 24, gap: 16, marginHorizontal: 16, padding: 18 },
  fill: { borderRadius: 3, height: 6 },
  heading: { alignItems: 'baseline', flexDirection: 'row', justifyContent: 'space-between' },
  icon: { alignItems: 'center', borderRadius: 18, height: 36, justifyContent: 'center', width: 36 },
  list: { gap: 14 },
  meta: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 12 },
  more: {
    alignItems: 'center',
    alignSelf: 'center',
    flexDirection: 'row',
    gap: 4,
    minHeight: 44,
    paddingHorizontal: 12,
  },
  moreText: { color: colors.link, fontFamily: fonts.semibold, fontSize: 14 },
  name: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 15 },
  row: { alignItems: 'center', flexDirection: 'row', gap: 12 },
  rowBody: { flex: 1, gap: 6 },
  rowLine: { alignItems: 'center', flexDirection: 'row', gap: 10 },
  segment: { height: 12 },
  stack: { borderRadius: 6, flexDirection: 'row', gap: 2, overflow: 'hidden' },
  subtitle: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  track: {
    backgroundColor: colors.chip,
    borderRadius: 3,
    flex: 1,
    height: 6,
    overflow: 'hidden',
  },
})
