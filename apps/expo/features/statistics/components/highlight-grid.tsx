import { Feather } from '@expo/vector-icons'
import { StyleSheet, Text, View } from 'react-native'

import { colors, fonts } from '@/features/ui/theme'

export type Highlight = {
  icon: 'calendar' | 'trending-up' | 'divide' | 'check-circle' | 'award'
  label: string
  value: string
  detail?: string
}

const tints = [colors.butter, colors.lavender, colors.sage, colors.peachSoft]

/** Plain facts about the period, two per row. */
export function HighlightGrid({ items }: { items: Highlight[] }) {
  return (
    <View style={styles.grid}>
      {items.map((item, index) => (
        <View
          accessibilityLabel={`${item.label}: ${item.value}${item.detail ? `, ${item.detail}` : ''}`}
          accessible
          key={item.label}
          style={[styles.tile, { backgroundColor: tints[index % tints.length] }]}
        >
          <View style={styles.iconRow}>
            <Feather color={colors.text} name={item.icon} size={14} />
            <Text numberOfLines={1} style={styles.label}>
              {item.label}
            </Text>
          </View>
          <Text adjustsFontSizeToFit minimumFontScale={0.8} numberOfLines={1} style={styles.value}>
            {item.value}
          </Text>
          {item.detail ? (
            <Text numberOfLines={1} style={styles.detail}>
              {item.detail}
            </Text>
          ) : null}
        </View>
      ))}
    </View>
  )
}

const styles = StyleSheet.create({
  detail: { color: colors.text, fontFamily: fonts.regular, fontSize: 12, opacity: 0.75 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginHorizontal: 16 },
  iconRow: { alignItems: 'center', flexDirection: 'row', gap: 6 },
  label: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 12 },
  tile: { borderRadius: 20, flexBasis: '47%', flexGrow: 1, gap: 6, minHeight: 96, padding: 14 },
  value: { color: colors.text, fontFamily: fonts.amount, fontSize: 19, letterSpacing: -0.3 },
})
