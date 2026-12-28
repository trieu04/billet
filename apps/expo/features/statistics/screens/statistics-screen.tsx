import { Feather } from '@expo/vector-icons'
import { router, useFocusEffect, useLocalSearchParams } from 'expo-router'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Animated, ScrollView, type ScrollViewInstance, StyleSheet, Text, View } from 'react-native'
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context'

import { apiRequest } from '@/features/api/client'
import { localDate } from '@/features/api/format'
import type { Budget, Category, SpendingReport } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import { spokenAmounts } from '@/features/ui/money-display'
import { type MoneyFormat, useMoneyVisibility } from '@/features/ui/money-visibility'
import { cardShadow } from '@/features/ui/card'
import { headerHeight } from '@/features/ui/header-metrics'
import { AnimatedPressable, useEntranceAnimation } from '@/features/ui/motion'
import { Skeleton, SkeletonGroup } from '@/features/ui/skeleton'
import { colors, fonts } from '@/features/ui/theme'
import { BudgetCard } from '../components/budget-card'
import { CategoryBreakdown } from '../components/category-breakdown'
import { type Highlight, HighlightGrid } from '../components/highlight-grid'
import { PeriodSwitcher } from '../components/period-switcher'
import { SpendingChart } from '../components/spending-chart'
import {
  averageMinor,
  budgetMonthLabel,
  budgetPace,
  type ChartBucket,
  chartBuckets,
  comparisonSummary,
  defaultBucketKey,
  elapsedDays,
  formatInsightDay,
  linkedPeriod,
  weekDailyLimit,
  offsetForDate,
  peakBucket,
  periodTitle,
  reportQuery,
  type ReportWindow,
  reportWindow,
  type StatisticsPeriod,
} from './statistics-model'

const currency = 'VND'

function deviceTimezone() {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Ho_Chi_Minh'
}

export function StatisticsScreen() {
  const insets = useSafeAreaInsets()
  const scrollRef = useRef<ScrollViewInstance>(null)
  const firstFocus = useRef(true)
  const [period, setPeriod] = useState<StatisticsPeriod>('week')
  const [offset, setOffset] = useState(0)
  const [today, setToday] = useState(() => new Date())
  const todayRef = useRef(today)
  const [selectedKey, setSelectedKey] = useState<string | null>(null)
  // Months follow the budget cycle; its start day arrives with the first budget overview.
  const [cycleStartDay, setCycleStartDay] = useState(1)
  // A link (a summary notification) names a day inside the period to open. The offset follows
  // from it once the cycle start day is known, until the user moves on.
  const [anchorDate, setAnchorDate] = useState<string | null>(null)
  const params = useLocalSearchParams<{ period?: string; date?: string }>()
  const paramsKey = `${params.period ?? ''}|${params.date ?? ''}`
  const [appliedParams, setAppliedParams] = useState('|')
  if (paramsKey !== appliedParams) {
    setAppliedParams(paramsKey)
    const linked = linkedPeriod(params)
    if (linked) {
      setPeriod(linked.period)
      setOffset(0)
      setAnchorDate(linked.date)
      setSelectedKey(null)
    }
  }
  const shownOffset =
    anchorDate === null ? offset : offsetForDate(period, anchorDate, today, cycleStartDay)
  const requested = useMemo(
    () => reportWindow(period, shownOffset, today, cycleStartDay),
    [cycleStartDay, shownOffset, period, today],
  )
  const query = reportQuery(requested, deviceTimezone(), currency)
  const heading = periodTitle(requested, today)

  const load = useCallback(
    async (token: string) => {
      const [report, budget] = await Promise.all([
        apiRequest<SpendingReport>(`/reports/spending?${query}`, { token }),
        // Months show their own cycle; weeks need the cycle in progress for the daily limit.
        requested.cycleKey || requested.period === 'week'
          ? apiRequest<Budget>(
              `/budgets?${requested.cycleKey ? `month=${requested.cycleKey}&` : ''}currency=${currency}`,
              { token },
            ).catch(() => null)
          : Promise.resolve(null),
      ])
      // A changed start day moves the month window, which reloads with the new bounds.
      if (budget) setCycleStartDay(budget.cycle.startDay)
      return { budget, query, report, range: requested }
    },
    [query, requested],
  )
  const { data, error, loading, refresh } = useApiResource(load)
  const loadCategories = useCallback(
    (token: string) => apiRequest<Category[]>('/categories', { token }),
    [],
  )
  const { data: catalog, refresh: refreshCategories } = useApiResource(loadCategories)
  const stale = data !== null && data.query !== query
  const busy = loading || stale
  // A failed load for another period must not leave the old numbers under the new title.
  const failedSwitch = stale && error !== null && !loading

  useFocusEffect(
    useCallback(() => {
      if (firstFocus.current) {
        firstFocus.current = false
        return
      }
      const now = new Date()
      // A new day moves the range, which reloads on its own; otherwise pick up edits made elsewhere.
      if (localDate(now) !== localDate(todayRef.current)) {
        todayRef.current = now
        setToday(now)
      } else void refresh()
      void refreshCategories()
    }, [refresh, refreshCategories]),
  )

  useEffect(() => {
    const frame = requestAnimationFrame(() =>
      scrollRef.current?.scrollTo({ animated: false, y: 0 }),
    )
    return () => cancelAnimationFrame(frame)
  }, [period])

  const changePeriod = (next: StatisticsPeriod) => {
    if (next === period) return
    setPeriod(next)
    setOffset(0)
    setAnchorDate(null)
    setSelectedKey(null)
  }
  const move = (step: number) => {
    setOffset(Math.min(0, shownOffset + step))
    setAnchorDate(null)
    setSelectedKey(null)
  }

  return (
    <SafeAreaView edges={[]} style={styles.safe}>
      <ScrollView
        contentContainerStyle={[styles.content, { paddingTop: headerHeight(insets.top) + 4 }]}
        contentInsetAdjustmentBehavior="never"
        ref={scrollRef}
        showsVerticalScrollIndicator={false}
      >
        <PeriodSwitcher
          canGoForward={shownOffset < 0}
          caption={heading.caption}
          onBack={() => move(-1)}
          onForward={() => move(1)}
          onPeriodChange={changePeriod}
          onReset={() => move(-shownOffset)}
          period={period}
          title={heading.title}
        />
        {data && !failedSwitch ? (
          <View style={[styles.body, busy && styles.bodyBusy]}>
            <ReportBody
              budget={data.budget}
              catalog={catalog}
              onSelect={setSelectedKey}
              report={data.report}
              selectedKey={selectedKey}
              stale={stale}
              today={today}
              range={data.range}
            />
          </View>
        ) : error ? (
          <ErrorCard message={error} onRetry={() => void refresh()} />
        ) : (
          <LoadingSkeleton />
        )}
        {data && !stale && error && !loading ? (
          <ErrorCard message={error} onRetry={() => void refresh()} />
        ) : null}
      </ScrollView>
    </SafeAreaView>
  )
}

type ReportBodyProps = {
  budget: Budget | null
  catalog: Category[] | null
  onSelect: (key: string) => void
  report: SpendingReport
  selectedKey: string | null
  stale: boolean
  today: Date
  range: ReportWindow
}

function ReportBody({
  budget,
  catalog,
  onSelect,
  report,
  selectedKey,
  stale,
  today,
  range,
}: ReportBodyProps) {
  const heroEntrance = useEntranceAnimation(0, 8)
  const chartEntrance = useEntranceAnimation(60, 10)
  const restEntrance = useEntranceAnimation(120, 12)
  const buckets = chartBuckets(range, report.series, today)
  const reached = buckets.filter((bucket) => !bucket.isFuture)
  const selected =
    selectedKey && reached.some((bucket) => bucket.key === selectedKey)
      ? selectedKey
      : defaultBucketKey(reached)
  const comparison = comparisonSummary(report)
  const { format } = useMoneyVisibility()
  const empty = report.count === 0
  const bucketAverage = reached.length ? Number(report.totalMinor) / reached.length : 0
  // Show the budget only for the cycle this report covers, so `spentMinor` matches the total.
  const budgetMonth =
    range.period === 'month' && budget?.cycle.startDate === localDate(range.start) ? budget : null
  const pace = budgetMonth ? budgetPace(budgetMonth) : null
  const dailyLimit = weekDailyLimit(range, budget)
  const elapsed = elapsedDays(range)

  return (
    <>
      <Animated.View
        accessibilityLabel={spokenAmounts(
          `Tổng chi ${format(report.totalMinor, report.currency)}, ${report.count} khoản. ${comparison.text} ${comparison.detail}.`,
        )}
        accessible
        style={[styles.hero, heroEntrance]}
      >
        <Text style={styles.heroLabel}>Tổng chi</Text>
        <Text adjustsFontSizeToFit numberOfLines={1} selectable style={styles.total}>
          {format(report.totalMinor, report.currency)}
        </Text>
        <View style={styles.heroMeta}>
          <View style={[styles.chip, chipTone[comparison.tone]]}>
            <Text style={[styles.chipText, chipTextTone[comparison.tone]]}>{comparison.text}</Text>
          </View>
          <Text style={styles.heroDetail}>
            {comparison.detail} · {report.count} khoản
          </Text>
        </View>
      </Animated.View>

      {empty ? (
        <Animated.View style={chartEntrance}>
          <EmptyCard canCapture={range.isCurrent} />
        </Animated.View>
      ) : (
        <Animated.View style={chartEntrance}>
          <SpendingChart
            animationKey={`${range.period}:${range.start.toISOString()}:${stale ? 'stale' : report.totalMinor}`}
            averageMinor={reached.length > 1 ? bucketAverage : null}
            buckets={buckets}
            currency={report.currency}
            dailyLimitMinor={dailyLimit}
            onSelect={onSelect}
            selectedKey={selected}
          />
        </Animated.View>
      )}

      <Animated.View style={[styles.stack, restEntrance]}>
        {budgetMonth && pace ? (
          <BudgetCard
            budget={budgetMonth}
            daysLeft={pace.daysLeft}
            elapsedShare={pace.elapsedShare}
            monthLabel={budgetMonthLabel(budgetMonth.month)}
            onSetBudget={
              budgetMonth.today
                ? () => router.push({ params: { section: 'budget' }, pathname: '/settings' })
                : null
            }
          />
        ) : null}
        {!empty && report.categories.length ? (
          <CategoryBreakdown
            catalog={catalog}
            categories={report.categories}
            currency={report.currency}
            limits={budgetMonth?.categories}
          />
        ) : null}
        {!empty ? (
          <View style={styles.section}>
            <Text accessibilityRole="header" style={styles.sectionTitle}>
              Điểm nhấn
            </Text>
            <HighlightGrid items={highlights(report, range, buckets, elapsed, format)} />
          </View>
        ) : null}
      </Animated.View>
    </>
  )
}

function highlights(
  report: SpendingReport,
  range: ReportWindow,
  buckets: ChartBucket[],
  elapsed: number,
  format: MoneyFormat,
): Highlight[] {
  const money = (value: string) => format(value, report.currency)
  const reached = buckets.filter((bucket) => !bucket.isFuture)
  const topDay = report.insights.find((insight) => insight.type === 'highest_spend_day')
  const perItem: Highlight = {
    detail: `${report.count} khoản`,
    icon: 'divide',
    label: 'Trung bình mỗi khoản',
    value: money(averageMinor(report.totalMinor, report.count)),
  }
  const busiestDay: Highlight | null = topDay
    ? {
        detail: formatInsightDay(topDay.date),
        icon: 'award',
        label: 'Ngày chi nhiều nhất',
        value: money(topDay.amountMinor),
      }
    : null

  if (range.period === 'year') {
    const peak = peakBucket(reached)
    return [
      {
        detail: `${reached.length} tháng`,
        icon: 'calendar',
        label: 'Trung bình mỗi tháng',
        value: money(averageMinor(report.totalMinor, reached.length)),
      },
      ...(peak
        ? [
            {
              detail: peak.label,
              icon: 'trending-up' as const,
              label: 'Tháng chi nhiều nhất',
              value: money(String(peak.amount)),
            },
          ]
        : []),
      ...(busiestDay ? [busiestDay] : []),
      perItem,
    ]
  }

  const activeDays = reached.filter((bucket) => bucket.count > 0).length
  return [
    {
      detail: `${elapsed} ngày`,
      icon: 'calendar',
      label: 'Trung bình mỗi ngày',
      value: money(averageMinor(report.totalMinor, elapsed)),
    },
    ...(busiestDay ? [busiestDay] : []),
    perItem,
    {
      detail: `${Math.round((activeDays / Math.max(1, elapsed)) * 100)}% số ngày`,
      icon: 'check-circle',
      label: 'Ngày có ghi chép',
      value: `${activeDays}/${elapsed} ngày`,
    },
  ]
}

function EmptyCard({ canCapture }: { canCapture: boolean }) {
  return (
    <View style={[cardShadow, styles.empty]}>
      <View style={styles.emptyIcon}>
        <Feather color={colors.text} name="bar-chart-2" size={22} />
      </View>
      <Text style={styles.emptyTitle}>Chưa có khoản chi trong kỳ này</Text>
      <Text style={styles.emptyText}>
        {canCapture
          ? 'Ghi lại khoảnh khắc chi tiêu đầu tiên, Billet sẽ tự vẽ biểu đồ cho bạn.'
          : 'Thử chọn một kỳ khác để xem lại chi tiêu.'}
      </Text>
      {canCapture ? (
        <AnimatedPressable
          accessibilityRole="button"
          onPress={() => router.push('/capture')}
          style={styles.emptyAction}
        >
          <Feather color="#3A1D0E" name="camera" size={17} />
          <Text style={styles.emptyActionText}>Ghi khoản chi</Text>
        </AnimatedPressable>
      ) : null}
    </View>
  )
}

function ErrorCard({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <View accessibilityLiveRegion="polite" style={styles.error}>
      <Feather color={colors.linkStrong} name="wifi-off" size={16} />
      <Text style={styles.errorText}>{message}</Text>
      <AnimatedPressable
        accessibilityRole="button"
        hitSlop={8}
        onPress={onRetry}
        style={styles.retry}
      >
        <Text style={styles.retryText}>Thử lại</Text>
      </AnimatedPressable>
    </View>
  )
}

function LoadingSkeleton() {
  return (
    <SkeletonGroup label="Đang tải thống kê" style={styles.skeleton}>
      <Skeleton height={14} radius={6} style={styles.skeletonLine} width={70} />
      <Skeleton height={40} radius={6} style={styles.skeletonLine} width={200} />
      <Skeleton height={230} radius={24} style={styles.skeletonCard} />
      <Skeleton height={180} radius={24} style={styles.skeletonCard} />
    </SkeletonGroup>
  )
}

const chipTone = StyleSheet.create({
  down: { backgroundColor: colors.sage },
  flat: { backgroundColor: colors.chip },
  none: { backgroundColor: colors.chip },
  up: { backgroundColor: colors.peachSoft },
})

const chipTextTone = StyleSheet.create({
  down: { color: colors.greenText },
  flat: { color: colors.textSecondary },
  none: { color: colors.textSecondary },
  up: { color: colors.linkStrong },
})

const styles = StyleSheet.create({
  body: { gap: 12 },
  bodyBusy: { opacity: 0.55 },
  chip: { borderRadius: 11, paddingHorizontal: 9, paddingVertical: 3 },
  chipText: { fontFamily: fonts.semibold, fontSize: 13 },
  content: { gap: 12, paddingBottom: 124 },
  empty: {
    alignItems: 'center',
    borderRadius: 24,
    gap: 8,
    marginHorizontal: 16,
    paddingHorizontal: 24,
    paddingVertical: 28,
  },
  emptyAction: {
    alignItems: 'center',
    backgroundColor: colors.peach,
    borderRadius: 22,
    flexDirection: 'row',
    gap: 8,
    height: 44,
    marginTop: 8,
    paddingHorizontal: 18,
  },
  emptyActionText: { color: '#3A1D0E', fontFamily: fonts.semibold, fontSize: 15 },
  emptyIcon: {
    alignItems: 'center',
    backgroundColor: colors.butter,
    borderRadius: 26,
    height: 52,
    justifyContent: 'center',
    marginBottom: 4,
    width: 52,
  },
  emptyText: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 14,
    lineHeight: 20,
    textAlign: 'center',
  },
  emptyTitle: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16, textAlign: 'center' },
  error: {
    alignItems: 'center',
    backgroundColor: colors.peachSoft,
    borderRadius: 16,
    flexDirection: 'row',
    gap: 10,
    marginHorizontal: 16,
    paddingHorizontal: 14,
    paddingVertical: 10,
  },
  errorText: { color: colors.linkStrong, flex: 1, fontFamily: fonts.medium, fontSize: 14 },
  hero: { gap: 4, marginHorizontal: 20, marginTop: 6 },
  heroDetail: {
    color: colors.textSecondary,
    flexShrink: 1,
    fontFamily: fonts.regular,
    fontSize: 13,
  },
  heroLabel: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  heroMeta: { alignItems: 'center', flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  retry: { justifyContent: 'center', minHeight: 32, paddingHorizontal: 6 },
  retryText: { color: colors.linkStrong, fontFamily: fonts.semibold, fontSize: 14 },
  safe: { backgroundColor: colors.canvas, flex: 1 },
  section: { gap: 10 },
  sectionTitle: {
    color: colors.text,
    fontFamily: fonts.semibold,
    fontSize: 16,
    marginHorizontal: 20,
    marginTop: 4,
  },
  skeleton: { gap: 12, marginTop: 6 },
  skeletonCard: { marginHorizontal: 16, width: 'auto' },
  skeletonLine: { marginHorizontal: 20 },
  stack: { gap: 12 },
  total: { color: colors.text, fontFamily: fonts.amount, fontSize: 42, letterSpacing: -1.2 },
})
