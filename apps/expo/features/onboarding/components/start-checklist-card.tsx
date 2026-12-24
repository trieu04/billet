import { Feather } from '@expo/vector-icons'
import { router, useFocusEffect } from 'expo-router'
import { useCallback, useEffect, useRef, useState } from 'react'
import { StyleSheet, Text, View } from 'react-native'

import type { Budget } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import { useSession } from '@/features/auth/session'
import { cardShadow } from '@/features/ui/card'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'

import { dismissChecklist, fetchProfile } from '../onboarding-api'
import {
  type ChecklistKey,
  checklistItems,
  checklistSummary,
  checklistView,
} from '../onboarding-model'
import { readOnboardingFlag, writeOnboardingFlag } from '../onboarding-storage'

async function loadChecklist(token: string) {
  const profile = await fetchProfile(token)
  const [celebrated, inviteClosedAt] = await Promise.all([
    readOnboardingFlag('checklistCelebrated', profile.id),
    readOnboardingFlag('budgetInviteClosedAt', profile.id),
  ])
  return { profile, celebrated: Boolean(celebrated), inviteClosedAt }
}

const open: Record<ChecklistKey, () => void> = {
  budget: () => router.push({ params: { section: 'budget' }, pathname: '/settings' }),
  firstMoment: () => router.push('/capture'),
  reminder: () => router.push({ params: { section: 'reminder' }, pathname: '/settings' }),
}

/**
 * "Bắt đầu với Billet" (F5) at the top of the journal. Progress follows the account's real data;
 * `budget` is the journal's own overview so both read the same cycle.
 */
export function StartChecklistCard({ budget }: { budget: Budget | null | undefined }) {
  const { token } = useSession()
  const { data, refresh } = useApiResource(loadChecklist)
  const [expanded, setExpanded] = useState(false)
  const [closed, setClosed] = useState(false)
  const [now] = useState(() => new Date())
  const firstFocus = useRef(true)

  // Steps are often done elsewhere (camera, Cài đặt): re-read when the journal comes back.
  useFocusEffect(
    useCallback(() => {
      if (firstFocus.current) {
        firstFocus.current = false
        return
      }
      void refresh()
    }, [refresh]),
  )

  const settings = data?.profile.settings
  const items = data
    ? checklistItems({
        expenseCount: data.profile.expenseCount,
        budgetSet: Boolean(budget?.isSet),
        reminderEnabled: Boolean(settings?.reminderEnabled),
      })
    : []
  const view =
    data && budget !== undefined
      ? checklistView({
          items,
          dismissedAt: settings?.checklistDismissedAt ?? null,
          celebrated: data.celebrated,
          inviteClosedAt: data.inviteClosedAt,
          now,
        })
      : 'hidden'
  const userId = data?.profile.id

  // The celebration shows once: remember it as soon as it is on screen.
  useEffect(() => {
    if (view === 'celebrate' && userId)
      void writeOnboardingFlag('checklistCelebrated', userId, new Date().toISOString())
  }, [userId, view])

  if (closed || view === 'hidden' || !data) return null
  const summary = checklistSummary(items)

  if (view === 'budgetInvite')
    return (
      <View style={[cardShadow, styles.invite]}>
        <AnimatedPressable
          accessibilityRole="button"
          onPress={open.budget}
          style={styles.inviteBody}
        >
          <Feather color={colors.link} name="target" size={18} />
          <Text style={styles.inviteText}>Đặt ngân sách để biết mỗi ngày nên chi bao nhiêu</Text>
        </AnimatedPressable>
        <AnimatedPressable
          accessibilityHint="Ẩn lời mời này trong 30 ngày"
          accessibilityLabel="Đóng"
          accessibilityRole="button"
          onPress={() => {
            setClosed(true)
            void writeOnboardingFlag(
              'budgetInviteClosedAt',
              data.profile.id,
              new Date().toISOString(),
            )
          }}
          style={styles.iconButton}
        >
          <Feather color={colors.textSecondary} name="x" size={18} />
        </AnimatedPressable>
      </View>
    )

  if (view === 'celebrate')
    return (
      <View accessibilityLiveRegion="polite" style={[cardShadow, styles.card, styles.celebrate]}>
        <View style={styles.headingRow}>
          <Feather color={colors.greenText} name="award" size={20} />
          <Text accessibilityRole="header" style={styles.title}>
            Xong cả ba bước
          </Text>
        </View>
        <Text style={styles.hint}>
          Billet đã sẵn sàng: chụp khi chi, xem nhịp mỗi ngày và nhận lời nhắc đúng giờ.
        </Text>
        <AnimatedPressable
          accessibilityRole="button"
          onPress={() => setClosed(true)}
          style={styles.textButton}
        >
          <Text style={styles.textButtonLabel}>Đóng</Text>
        </AnimatedPressable>
      </View>
    )

  if (view === 'collapsed' && !expanded)
    return (
      <AnimatedPressable
        accessibilityHint="Mở danh sách các bước"
        accessibilityLabel={summary.line}
        accessibilityRole="button"
        accessibilityState={{ expanded: false }}
        onPress={() => setExpanded(true)}
        style={[cardShadow, styles.collapsed]}
      >
        <Progress done={summary.done} total={summary.total} compact />
        <Text numberOfLines={2} style={styles.collapsedText}>
          {summary.line}
        </Text>
        <Feather color={colors.textSecondary} name="chevron-down" size={18} />
      </AnimatedPressable>
    )

  return (
    <View style={[cardShadow, styles.card]}>
      <View style={styles.headingRow}>
        <Text accessibilityRole="header" style={[styles.title, styles.flex]}>
          Bắt đầu với Billet
        </Text>
        <Text style={styles.count}>{summary.progress}</Text>
      </View>
      <Progress done={summary.done} total={summary.total} />
      <View style={styles.items}>
        {items.map((item) => (
          <AnimatedPressable
            accessibilityLabel={`${item.label}${item.done ? ', đã xong' : ''}`}
            accessibilityRole="button"
            accessibilityState={{ checked: item.done }}
            disabled={item.done}
            key={item.key}
            onPress={open[item.key]}
            style={styles.item}
          >
            <Feather
              color={item.done ? colors.greenText : colors.textSecondary}
              name={item.done ? 'check-circle' : 'circle'}
              size={20}
            />
            <Text style={[styles.itemText, item.done && styles.itemDone]}>{item.label}</Text>
            {item.done ? null : (
              <Feather color={colors.textSecondary} name="chevron-right" size={18} />
            )}
          </AnimatedPressable>
        ))}
      </View>
      <View style={styles.footer}>
        {view === 'collapsed' ? (
          <AnimatedPressable
            accessibilityRole="button"
            accessibilityState={{ expanded: true }}
            onPress={() => setExpanded(false)}
            style={styles.textButton}
          >
            <Text style={styles.textButtonLabel}>Thu gọn</Text>
          </AnimatedPressable>
        ) : null}
        <AnimatedPressable
          accessibilityHint="Không hiện thẻ này nữa trên mọi thiết bị"
          accessibilityRole="button"
          onPress={() => {
            setClosed(true)
            if (token) void dismissChecklist(token).catch(() => undefined)
          }}
          style={styles.textButton}
        >
          <Text style={styles.textButtonLabel}>Ẩn</Text>
        </AnimatedPressable>
      </View>
    </View>
  )
}

function Progress({ compact, done, total }: { compact?: boolean; done: number; total: number }) {
  return (
    <View
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={[styles.segments, compact && styles.segmentsCompact]}
    >
      {Array.from({ length: total }, (_, index) => (
        <View key={index} style={[styles.segment, index < done && styles.segmentDone]} />
      ))}
    </View>
  )
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: colors.card,
    borderRadius: 22,
    gap: 12,
    marginHorizontal: 16,
    marginVertical: 8,
    padding: 18,
  },
  celebrate: { backgroundColor: '#EEF5EA' },
  collapsed: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 18,
    flexDirection: 'row',
    gap: 12,
    marginHorizontal: 16,
    marginVertical: 8,
    minHeight: 52,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
  collapsedText: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 14 },
  count: { color: colors.textSecondary, fontFamily: fonts.semibold, fontSize: 14 },
  flex: { flex: 1 },
  footer: { flexDirection: 'row', gap: 8, justifyContent: 'flex-end' },
  headingRow: { alignItems: 'center', flexDirection: 'row', gap: 8 },
  hint: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 14, lineHeight: 20 },
  iconButton: { alignItems: 'center', height: 44, justifyContent: 'center', width: 44 },
  invite: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 18,
    flexDirection: 'row',
    marginHorizontal: 16,
    marginVertical: 8,
    paddingLeft: 16,
  },
  inviteBody: { alignItems: 'center', flex: 1, flexDirection: 'row', gap: 10, minHeight: 52 },
  inviteText: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 14 },
  item: { alignItems: 'center', flexDirection: 'row', gap: 12, minHeight: 44 },
  itemDone: { color: colors.textSecondary, textDecorationLine: 'line-through' },
  itemText: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 15 },
  items: { gap: 2 },
  segment: { backgroundColor: colors.line, borderRadius: 2, flex: 1, height: 4 },
  segmentDone: { backgroundColor: colors.greenText },
  segments: { flexDirection: 'row', gap: 4 },
  segmentsCompact: { width: 42 },
  textButton: {
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 44,
    paddingHorizontal: 12,
  },
  textButtonLabel: { color: colors.link, fontFamily: fonts.semibold, fontSize: 14 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
})
