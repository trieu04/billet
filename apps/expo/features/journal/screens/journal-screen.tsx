import { Feather } from '@expo/vector-icons'
import {
  router,
  useFocusEffect,
  useIsFocused,
  useLocalSearchParams,
  useNavigation,
} from 'expo-router'
import {
  Animated,
  type LayoutChangeEvent,
  Pressable,
  ScrollView,
  type ScrollViewInstance,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
  type ViewInstance,
} from 'react-native'
import { useCallback, useEffect, useEffectEvent, useRef, useState } from 'react'
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context'

import { apiRequest } from '@/features/api/client'
import { startOfLocalDay } from '@/features/api/format'
import type { Category, ExpenseList } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import { useSession } from '@/features/auth/session'
import { TodayPaceStrip, useBudgetOverview } from '@/features/budget'
import { StartChecklistCard } from '@/features/onboarding'
import { ExpenseTicket, mergeSavedCaptures, useCaptureFlow } from '@/features/expense'
import { spokenAmounts } from '@/features/ui/money-display'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { headerHeight } from '@/features/ui/header-metrics'
import { AnimatedPressable, useEntranceAnimation, useReducedMotion } from '@/features/ui/motion'
import { expenseCardWidth, expensePhotoAspectRatio } from '@/features/ui/media'
import { Skeleton, SkeletonGroup } from '@/features/ui/skeleton'
import { colors, fonts } from '@/features/ui/theme'
import {
  formatJournalDay,
  groupExpensesByDay,
  journalDayKey,
  journalWindowStartKey,
  parseJournalFocusDay,
  startOfJournalDay,
  withFocusedDay,
} from './journal-model'
import { loadAllJournalPages } from './journal-pages'

/** The parts of the tab navigator this screen uses; `index` is the journal tab's route. */
type JournalTabNavigation = {
  addListener(
    type: 'state',
    listener: (event: { data: { state: { index: number; routes: { name: string }[] } } }) => void,
  ): () => void
  setParams(params: { at?: string; day?: string }): void
}

export function JournalScreen() {
  const { token } = useSession()
  const { format } = useMoneyVisibility()
  const [today] = useState(() => new Date())
  const [recentStart] = useState(() => journalWindowStartKey(journalDayKey(today)))
  const { width: windowWidth } = useWindowDimensions()
  const insets = useSafeAreaInsets()
  const scrollRef = useRef<ScrollViewInstance>(null)
  const photoTarget = useRef<ViewInstance>(null)
  const firstFocus = useRef(true)
  const focused = useIsFocused()
  const { captures, insertingId, insertPhoto, reconcileCaptures } = useCaptureFlow()
  const momentsEntrance = useEntranceAnimation(40, 8)
  const reducedMotion = useReducedMotion()
  const pinnedTop = headerHeight(insets.top)
  // The calendar opens a day here with `day`; `at` tells two opens of the same day apart.
  const params = useLocalSearchParams<{ at?: string; day?: string }>()
  const navigation = useNavigation<JournalTabNavigation>()
  const hasFocusParams = useRef(false)
  useEffect(() => {
    hasFocusParams.current = params.day !== undefined || params.at !== undefined
  }, [params.at, params.day])
  const focusDay = parseJournalFocusDay(params.day)
  const focusRequest = focusDay ? `${focusDay}@${params.at ?? ''}` : null
  // Reaching back to an older focused day stretches the window; a recent one reuses it.
  const windowStart = focusDay && focusDay < recentStart ? focusDay : recentStart
  const load = useCallback(
    async (token: string) => {
      const from = startOfJournalDay(windowStart)
      const list = await loadAllJournalPages((cursor) => {
        const query = new URLSearchParams({ from: from.toISOString(), limit: '100' })
        if (cursor) query.set('cursor', cursor)
        return apiRequest<ExpenseList>(`/expenses?${query.toString()}`, { token })
      })
      // Remember the first day this list covers, so an empty shelf is only claimed for days it saw.
      return { list, windowStart }
    },
    [windowStart],
  )
  const { data, error, loading, refresh } = useApiResource(load)
  const loadCategories = useCallback(
    (token: string) => apiRequest<Category[]>('/categories', { token }),
    [],
  )
  const { data: categories, refresh: refreshCategories } = useApiResource(loadCategories)
  const { data: overview, refresh: refreshBudget } = useBudgetOverview()
  useEffect(() => {
    if (data) reconcileCaptures(data.list.data)
  }, [data, reconcileCaptures])
  useFocusEffect(
    useCallback(() => {
      if (firstFocus.current) {
        firstFocus.current = false
        return
      }
      void refresh()
      void refreshCategories()
      void refreshBudget()
    }, [refresh, refreshBudget, refreshCategories]),
  )
  // A calendar open lasts until another tab is chosen: then `day` is dropped, so coming back shows
  // the recent timeline instead of the old day and its stretched window. Opening an expense pushes
  // over the tabs without changing the active tab, so the opened day is still there on return.
  useEffect(
    () =>
      navigation.addListener('state', (event) => {
        const { state } = event.data
        if (!hasFocusParams.current || state.routes[state.index]?.name === 'index') return
        hasFocusParams.current = false
        navigation.setParams({ at: undefined, day: undefined })
      }),
    [navigation],
  )
  const journal = mergeSavedCaptures(data?.list ?? null, captures, startOfLocalDay())
  const expenses = journal.data
  // The loaded list must reach the focused day before it may say that day is empty; until then
  // (a new window still loading, or failing) the shelf neither appears nor gets revealed.
  const focusCovered = focusDay !== null && data !== null && data.windowStart <= focusDay
  const dayGroups = withFocusedDay(groupExpensesByDay(expenses), focusCovered ? focusDay : null)
  const momentsTop = useRef(0)
  const shelfTops = useRef(new Map<string, number>())
  const handledFocus = useRef<string | null>(null)
  const [highlightedDay, setHighlightedDay] = useState<string | null>(null)
  const [highlight] = useState(() => new Animated.Value(0))
  const scrollToDay = (day: string, animated: boolean) => {
    const top = shelfTops.current.get(day)
    if (top === undefined) return false
    scrollRef.current?.scrollTo({
      animated,
      y: Math.max(0, momentsTop.current + top - pinnedTop - 12),
    })
    return true
  }
  const revealFocusedDay = () => {
    if (!focusDay || !focusRequest || !focusCovered || handledFocus.current === focusRequest) return
    if (!scrollToDay(focusDay, !reducedMotion)) return
    handledFocus.current = focusRequest
    setHighlightedDay(focusDay)
    highlight.stopAnimation()
    highlight.setValue(reducedMotion ? 1 : 0)
    Animated.sequence([
      Animated.timing(highlight, {
        duration: reducedMotion ? 0 : 220,
        toValue: 1,
        useNativeDriver: false,
      }),
      Animated.delay(1100),
      Animated.timing(highlight, {
        duration: reducedMotion ? 0 : 700,
        toValue: 0,
        useNativeDriver: false,
      }),
    ]).start(({ finished }) => {
      if (finished) setHighlightedDay((current) => (current === focusDay ? null : current))
    })
  }
  const revealWhenReady = useEffectEvent(revealFocusedDay)
  useEffect(() => {
    const frame = requestAnimationFrame(revealWhenReady)
    return () => cancelAnimationFrame(frame)
  }, [dayGroups.length, focusCovered, focusRequest])
  const measureShelf = (key: string) => (event: LayoutChangeEvent) => {
    shelfTops.current.set(key, event.nativeEvent.layout.y)
    if (key !== focusDay) return
    // Shelves above may still settle after the scroll, so keep the opened day anchored meanwhile.
    if (highlightedDay === key) scrollToDay(key, false)
    else revealFocusedDay()
  }
  const highlightStyle = {
    backgroundColor: highlight.interpolate({
      inputRange: [0, 1],
      outputRange: ['rgba(248, 217, 200, 0)', 'rgba(248, 217, 200, 0.75)'],
    }),
  }
  const cardWidth = expenseCardWidth(windowWidth)
  const measureInsertion = useCallback(() => {
    if (!focused || !insertingId) return
    scrollRef.current?.scrollTo({ y: 0, animated: false })
    requestAnimationFrame(() =>
      photoTarget.current?.measureInWindow((x, y, width) => {
        if (width > 0)
          insertPhoto(insertingId, { x, y, width, height: width / expensePhotoAspectRatio })
      }),
    )
  }, [focused, insertPhoto, insertingId])
  useFocusEffect(
    useCallback(() => {
      const frame = requestAnimationFrame(measureInsertion)
      return () => cancelAnimationFrame(frame)
    }, [measureInsertion]),
  )

  return (
    <SafeAreaView edges={[]} style={styles.safe}>
      <ScrollView
        ref={scrollRef}
        contentInsetAdjustmentBehavior="never"
        contentContainerStyle={[styles.content, { paddingTop: headerHeight(insets.top) }]}
        showsVerticalScrollIndicator={false}
      >
        <StartChecklistCard budget={overview ? overview.budget : undefined} />
        <TodayPaceStrip budget={overview?.budget} />
        <Animated.View
          onLayout={(event) => {
            momentsTop.current = event.nativeEvent.layout.y
          }}
          style={[styles.moments, momentsEntrance]}
        >
          {loading && expenses.length === 0 ? <JournalSkeleton cardWidth={cardWidth} /> : null}
          {error ? (
            <Pressable accessibilityRole="button" onPress={() => void refresh()}>
              <Text style={styles.error}>{error} · Chạm để thử lại</Text>
            </Pressable>
          ) : null}
          {!loading && !error && dayGroups.length === 0 ? (
            <Text style={styles.empty}>
              Chưa có khoản chi hôm nay. Chụp khoảnh khắc đầu tiên nhé.
            </Text>
          ) : null}
          {dayGroups.map((group) => (
            <Animated.View
              key={group.key}
              onLayout={measureShelf(group.key)}
              style={[styles.dayShelf, group.key === highlightedDay && highlightStyle]}
            >
              <View
                accessibilityLabel={`${formatJournalDay(group.date, today)}, ${
                  group.expenses.length ? `${group.expenses.length} khoản` : 'chưa có khoản chi'
                }`}
                accessibilityRole="header"
                style={styles.dayHeader}
              >
                <View>
                  <Text style={styles.dayTitle}>{formatJournalDay(group.date, today)}</Text>
                  <Text style={styles.dayCount}>
                    {group.expenses.length
                      ? `${group.expenses.length} khoảnh khắc`
                      : 'Chưa có khoảnh khắc'}
                  </Text>
                </View>
                <Text
                  accessibilityLabel={spokenAmounts(format(group.totalMinor))}
                  style={styles.dayTotal}
                >
                  {format(group.totalMinor)}
                </Text>
              </View>
              {group.expenses.length === 0 ? (
                <View style={[styles.emptyShelf, { width: cardWidth }]}>
                  <Feather color={colors.textSecondary} name="sun" size={20} />
                  <Text style={styles.emptyShelfText}>Ngày này chưa ghi khoản chi nào.</Text>
                </View>
              ) : (
                <ScrollView
                  contentContainerStyle={styles.shelfContent}
                  decelerationRate="fast"
                  horizontal
                  showsHorizontalScrollIndicator={false}
                  snapToAlignment="start"
                  snapToInterval={cardWidth + 12}
                >
                  {group.expenses.map((expense, index) => (
                    <View
                      key={expense.id}
                      collapsable={false}
                      ref={expense.id === insertingId ? photoTarget : undefined}
                      onLayout={expense.id === insertingId ? measureInsertion : undefined}
                      style={{ width: cardWidth }}
                    >
                      <View style={expense.id === insertingId ? { opacity: 0 } : undefined}>
                        <ExpenseTicket
                          amount={format(expense.amountMinor, expense.currency)}
                          category={categories?.find((item) => item.id === expense.categoryId)}
                          mediaAssetId={expense.mediaAssetId ?? undefined}
                          mediaToken={token ?? undefined}
                          imageUri={
                            captures.find((capture) => capture.expense.id === expense.id)?.imageUri
                          }
                          onPress={() =>
                            router.push({ pathname: '/expense', params: { id: expense.id } })
                          }
                          overlay
                          store={expense.caption || expense.merchant || 'Khoản chi'}
                          variant={index % 2 ? 'peach' : 'sage'}
                        />
                      </View>
                      {expense.id === captures[0]?.expense.id ? (
                        <Text accessibilityLiveRegion="polite" style={styles.saved}>
                          Đã lưu vào dòng thời gian
                        </Text>
                      ) : null}
                    </View>
                  ))}
                </ScrollView>
              )}
            </Animated.View>
          ))}
        </Animated.View>
      </ScrollView>
      <AnimatedPressable
        accessibilityLabel="Thêm chi tiêu"
        accessibilityRole="button"
        onPress={() => router.push('/capture')}
        style={styles.capture}
      >
        <Feather color="#3A1D0E" name="camera" size={23} />
        <Text style={styles.captureText}>Thêm chi tiêu</Text>
      </AnimatedPressable>
    </SafeAreaView>
  )
}
/** One day shelf in the journal's shape while the first page loads. */
function JournalSkeleton({ cardWidth }: { cardWidth: number }) {
  return (
    <SkeletonGroup label="Đang tải nhật ký" style={styles.skeleton}>
      <View style={styles.skeletonHeader}>
        <View style={styles.skeletonTitles}>
          <Skeleton height={18} width={110} />
          <Skeleton height={12} width={80} />
        </View>
        <Skeleton height={18} width={90} />
      </View>
      <View style={styles.skeletonRow}>
        <Skeleton height={cardWidth * 1.25} radius={22} width={cardWidth} />
        <Skeleton height={cardWidth * 1.25} radius={22} width={cardWidth} />
      </View>
    </SkeletonGroup>
  )
}

const styles = StyleSheet.create({
  saved: {
    color: colors.link,
    fontFamily: fonts.medium,
    fontSize: 12,
    marginBottom: 8,
    marginLeft: 4,
  },
  capture: {
    alignItems: 'center',
    alignSelf: 'center',
    backgroundColor: colors.peach,
    borderRadius: 26,
    bottom: 106,
    flexDirection: 'row',
    gap: 8,
    height: 52,
    justifyContent: 'center',
    position: 'absolute',
    shadowColor: '#8A4A2E',
    shadowOffset: { width: 0, height: 10 },
    shadowOpacity: 0.3,
    shadowRadius: 20,
    width: 168,
  },
  captureText: { color: '#2A1206', fontFamily: fonts.semibold, fontSize: 16 },
  content: { paddingBottom: 190, paddingHorizontal: 16 },
  skeleton: { gap: 14 },
  skeletonHeader: { alignItems: 'flex-end', flexDirection: 'row', justifyContent: 'space-between' },
  skeletonRow: { flexDirection: 'row', gap: 12, overflow: 'hidden' },
  skeletonTitles: { gap: 6 },
  dayCount: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 12 },
  dayHeader: {
    alignItems: 'flex-end',
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingHorizontal: 4,
  },
  dayShelf: {
    borderRadius: 22,
    gap: 10,
    marginHorizontal: -8,
    marginVertical: -8,
    paddingHorizontal: 8,
    paddingVertical: 8,
  },
  dayTitle: { color: colors.text, fontFamily: fonts.semibold, fontSize: 18 },
  dayTotal: {
    color: colors.text,
    fontFamily: fonts.amount,
    fontSize: 16,
    fontVariant: ['tabular-nums'],
  },
  empty: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 15,
    textAlign: 'center',
  },
  emptyShelf: {
    alignItems: 'center',
    borderColor: colors.line,
    borderRadius: 18,
    borderStyle: 'dashed',
    borderWidth: 1.5,
    gap: 8,
    justifyContent: 'center',
    paddingHorizontal: 16,
    paddingVertical: 28,
  },
  emptyShelfText: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 14,
    textAlign: 'center',
  },
  error: { color: '#B3433C', fontFamily: fonts.medium, fontSize: 14, textAlign: 'center' },
  overline: {
    color: colors.textSecondary,
    fontFamily: fonts.semibold,
    fontSize: 12,
    letterSpacing: 0.6,
    marginLeft: 4,
  },
  moments: { gap: 20 },
  safe: { backgroundColor: colors.canvas, flex: 1 },
  shelfContent: { gap: 12, paddingRight: 28 },
})
