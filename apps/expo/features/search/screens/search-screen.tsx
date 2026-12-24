import { Feather } from '@expo/vector-icons'
import { type Href, router, useFocusEffect, useLocalSearchParams } from 'expo-router'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  SectionList,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native'
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context'

import { AuthenticatedImage } from '@/features/api/authenticated-image'
import { ApiError, apiRequest } from '@/features/api/client'
import type { Category, Expense } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import { useSession } from '@/features/auth/session'
import { categoryIcon } from '@/features/category/category-options'
import { StackHeader } from '@/features/ui/blur-header'
import { headerHeight } from '@/features/ui/header-metrics'
import { AnimatedPressable } from '@/features/ui/motion'
import { Skeleton, SkeletonGroup } from '@/features/ui/skeleton'
import { spokenAmounts } from '@/features/ui/money-display'
import { type MoneyFormat, useMoneyVisibility } from '@/features/ui/money-visibility'
import { colors, fonts } from '@/features/ui/theme'

import { DateRangeSheet } from '../components/date-range-sheet'
import { FilterSheet } from '../components/filter-sheet'
import { searchExpenses } from '../search-api'
import {
  activeFilterCount,
  type DayGroup,
  emptyFilters,
  filtersFromParams,
  filtersToParams,
  groupByDay,
  hasAnyFilter,
  periodOptions,
  type SearchFilters,
  type SearchPeriod,
} from '../search-model'

const QUERY_DEBOUNCE_MS = 300

type Results = {
  key: string
  items: Expense[]
  cursor: string | null
  totals: { currency: string; totalMinor: string; count: number }[]
  error: string | null
  /** When the first page loaded; day labels such as "Hôm nay" are relative to it. */
  loadedAt: Date
}

function totalsText(totals: Results['totals'], format: MoneyFormat) {
  const count = totals.reduce((sum, row) => sum + row.count, 0)
  const amounts = totals.map((row) => format(row.totalMinor, row.currency)).join(' · ')
  return count === 0 ? '' : `${count} khoản · ${amounts}`
}

function timeOf(expense: Expense) {
  const date = new Date(expense.occurredAt)
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

/** `/search`: find expenses by words, period and the filter sheet; state lives in the URL. */
export function SearchScreen() {
  const insets = useSafeAreaInsets()
  const { format } = useMoneyVisibility()
  const params = useLocalSearchParams()
  const paramsKey = JSON.stringify(params)
  // The params object changes identity on every render; its serialized form does not.
  const filters = useMemo(
    () => filtersFromParams(JSON.parse(paramsKey) as Record<string, string | string[]>),
    [paramsKey],
  )
  const filtersKey = JSON.stringify(filters)
  const { token, logout } = useSession()
  const [text, setText] = useState(filters.q)
  const [results, setResults] = useState<Results | null>(null)
  const [loadingMore, setLoadingMore] = useState(false)
  const [refreshTick, setRefreshTick] = useState(0)
  const [filterOpen, setFilterOpen] = useState(false)
  const [dateOpen, setDateOpen] = useState(false)
  const firstFocus = useRef(true)
  const loadCategories = useCallback(
    (accessToken: string) => apiRequest<Category[]>('/categories', { token: accessToken }),
    [],
  )
  const { data: categories } = useApiResource(loadCategories)
  const categoriesById = useMemo(
    () => new Map((categories ?? []).map((category) => [category.id, category])),
    [categories],
  )

  const apply = useCallback((next: SearchFilters) => router.setParams(filtersToParams(next)), [])

  useEffect(() => {
    if (text.trim() === filters.q) return
    const timer = setTimeout(() => apply({ ...filters, q: text.trim() }), QUERY_DEBOUNCE_MS)
    return () => clearTimeout(timer)
  }, [apply, filters, text])

  useEffect(() => {
    if (!token) return
    let active = true
    const key = filtersKey
    searchExpenses(token, filters, new Date())
      .then((page) => {
        if (!active) return
        setResults({
          key,
          items: page.data,
          cursor: page.nextCursor,
          totals: page.totals,
          error: null,
          loadedAt: new Date(),
        })
      })
      .catch(async (reason: unknown) => {
        if (!active) return
        if (reason instanceof ApiError && reason.status === 401) return logout()
        setResults({
          key,
          items: [],
          cursor: null,
          totals: [],
          error: reason instanceof Error ? reason.message : 'Không thể tìm kiếm',
          loadedAt: new Date(),
        })
      })
    return () => {
      active = false
    }
  }, [filters, filtersKey, logout, refreshTick, token])

  // Coming back from an edited or deleted expense reloads the results.
  useFocusEffect(
    useCallback(() => {
      if (firstFocus.current) {
        firstFocus.current = false
        return
      }
      setRefreshTick((tick) => tick + 1)
    }, []),
  )

  const current = results?.key === filtersKey ? results : null
  const groups = useMemo(
    () => (current ? groupByDay(current.items, current.loadedAt) : []),
    [current],
  )

  const loadMore = async () => {
    if (!token || !current?.cursor || loadingMore) return
    setLoadingMore(true)
    try {
      const page = await searchExpenses(token, filters, new Date(), current.cursor)
      setResults((previous) =>
        previous?.key === current.key
          ? { ...previous, items: [...previous.items, ...page.data], cursor: page.nextCursor }
          : previous,
      )
    } catch {
      // The list stays as is; scrolling again retries.
    } finally {
      setLoadingMore(false)
    }
  }

  const choosePeriod = (period: SearchPeriod) => {
    if (period === 'custom') return setDateOpen(true)
    apply({ ...filters, period: filters.period === period ? null : period, from: null, to: null })
  }
  const filterCount = activeFilterCount(filters)
  const summary = current ? totalsText(current.totals, format) : ''

  return (
    <SafeAreaView edges={[]} style={styles.safe}>
      <StackHeader>
        <AnimatedPressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          hitSlop={4}
          onPress={() => (router.canGoBack() ? router.back() : router.replace('/' as Href))}
          pressedScale={0.92}
          style={styles.back}
        >
          <Feather color={colors.text} name="chevron-left" size={24} />
        </AnimatedPressable>
        <View style={styles.searchField}>
          <Feather color={colors.textSecondary} name="search" size={17} />
          <TextInput
            accessibilityLabel="Tìm khoản chi"
            autoCorrect={false}
            autoFocus={!hasAnyFilter(filters)}
            maxLength={100}
            onChangeText={setText}
            placeholder="Ghi chú, tên chỗ, địa điểm"
            placeholderTextColor={colors.textSecondary}
            returnKeyType="search"
            style={styles.searchInput}
            value={text}
          />
          {text ? (
            <Pressable
              accessibilityLabel="Xóa nội dung tìm"
              accessibilityRole="button"
              hitSlop={10}
              onPress={() => setText('')}
            >
              <Feather color={colors.textSecondary} name="x-circle" size={17} />
            </Pressable>
          ) : null}
        </View>
      </StackHeader>

      <SectionList
        contentContainerStyle={{
          paddingBottom: insets.bottom + 32,
          paddingTop: headerHeight(insets.top) + 4,
        }}
        keyboardDismissMode="on-drag"
        keyboardShouldPersistTaps="handled"
        ListEmptyComponent={
          current ? (
            current.error ? (
              <EmptyState
                action="Thử lại"
                message={current.error}
                onAction={() => setRefreshTick((tick) => tick + 1)}
              />
            ) : (
              <EmptyState
                action={hasAnyFilter(filters) ? 'Xóa bộ lọc' : undefined}
                message={
                  hasAnyFilter(filters)
                    ? 'Không có khoản nào khớp. Thử bớt bộ lọc hoặc tìm từ khác.'
                    : 'Chưa có khoản chi nào.'
                }
                onAction={() => {
                  setText('')
                  apply(emptyFilters)
                }}
              />
            )
          ) : (
            <ResultsSkeleton />
          )
        }
        ListFooterComponent={
          loadingMore ? (
            <ActivityIndicator color={colors.textSecondary} style={styles.more} />
          ) : undefined
        }
        ListHeaderComponent={
          <View>
            <ScrollView
              contentContainerStyle={styles.chips}
              horizontal
              keyboardShouldPersistTaps="handled"
              showsHorizontalScrollIndicator={false}
            >
              <Chip
                icon="sliders"
                label={filterCount ? `Lọc · ${filterCount}` : 'Lọc'}
                onPress={() => setFilterOpen(true)}
                selected={filterCount > 0}
              />
              {periodOptions.map((option) => (
                <Chip
                  key={option.value}
                  label={
                    option.value === 'custom' && filters.period === 'custom' && filters.from
                      ? customLabel(filters)
                      : option.label
                  }
                  onPress={() => choosePeriod(option.value)}
                  selected={filters.period === option.value}
                />
              ))}
            </ScrollView>
            {summary ? (
              <Text accessibilityLiveRegion="polite" style={styles.summary}>
                {summary}
              </Text>
            ) : null}
          </View>
        }
        onEndReached={() => void loadMore()}
        onEndReachedThreshold={0.4}
        renderItem={({ item }) => (
          <ResultRow category={categoriesById.get(item.categoryId)} expense={item} token={token} />
        )}
        renderSectionHeader={({ section }) => <DayHeader group={section.group} />}
        sections={groups.map((group) => ({ key: group.date, group, data: group.expenses }))}
        stickySectionHeadersEnabled={false}
        style={styles.flex}
      />

      {filterOpen ? (
        <FilterSheet
          categories={categories ?? []}
          initial={filters}
          onApply={(next) => {
            setFilterOpen(false)
            apply(next)
          }}
          onCancel={() => setFilterOpen(false)}
        />
      ) : null}
      {dateOpen ? (
        <DateRangeSheet
          initialFrom={filters.from}
          initialTo={filters.to}
          onCancel={() => setDateOpen(false)}
          onDone={(from, to) => {
            setDateOpen(false)
            apply({ ...filters, period: 'custom', from, to })
          }}
          visible
        />
      ) : null}
    </SafeAreaView>
  )
}

function customLabel(filters: SearchFilters) {
  const short = (date: string) => `${Number(date.slice(8))}/${Number(date.slice(5, 7))}`
  if (!filters.from || !filters.to) return 'Chọn ngày…'
  const [first, last] = [filters.from, filters.to].sort()
  return first === last ? short(first) : `${short(first)} – ${short(last)}`
}

function Chip({
  label,
  icon,
  selected,
  onPress,
}: {
  label: string
  icon?: 'sliders'
  selected: boolean
  onPress: () => void
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected }}
      onPress={onPress}
      style={({ pressed }) => [
        styles.chip,
        selected && styles.chipSelected,
        pressed && styles.pressed,
      ]}
    >
      {icon ? <Feather color={selected ? colors.card : colors.text} name={icon} size={14} /> : null}
      <Text style={[styles.chipText, selected && styles.chipTextSelected]}>{label}</Text>
    </Pressable>
  )
}

function DayHeader({ group }: { group: DayGroup }) {
  const { format } = useMoneyVisibility()
  const total = group.totals.map((row) => format(row.totalMinor, row.currency)).join(' · ')
  return (
    <View accessibilityRole="header" style={styles.dayHeader}>
      <Text style={styles.dayLabel}>{group.label}</Text>
      <Text accessibilityLabel={spokenAmounts(total)} style={styles.dayTotal}>
        {total}
      </Text>
    </View>
  )
}

function ResultRow({
  expense,
  category,
  token,
}: {
  expense: Expense
  category: Category | undefined
  token: string | null
}) {
  const title = expense.caption || expense.merchant || category?.name || 'Khoản chi'
  const place = [expense.merchant !== title ? expense.merchant : null, expense.location]
    .filter(Boolean)
    .join(' · ')
  const detail = [timeOf(expense), place || category?.name].filter(Boolean).join(' · ')
  const { format } = useMoneyVisibility()
  const amount = format(expense.amountMinor, expense.currency)
  const icon = (
    <View style={[styles.thumb, styles.iconThumb, { backgroundColor: colors.chip }]}>
      <Feather
        color={category?.color ?? colors.textSecondary}
        name={categoryIcon(category?.icon ?? 'grid')}
        size={18}
      />
    </View>
  )

  return (
    <Pressable
      accessibilityHint="Mở chi tiết khoản chi"
      accessibilityLabel={`${title}, ${spokenAmounts(amount)}, ${detail}`}
      accessibilityRole="button"
      onPress={() => router.push({ pathname: '/expense', params: { id: expense.id } })}
      style={({ pressed }) => [styles.row, pressed && styles.pressed]}
    >
      {expense.mediaAssetId && token ? (
        <AuthenticatedImage
          accessibilityLabel=""
          fallback={icon}
          mediaAssetId={expense.mediaAssetId}
          style={styles.thumb}
          token={token}
        />
      ) : (
        icon
      )}
      <View style={styles.rowText}>
        <Text numberOfLines={1} style={styles.rowTitle}>
          {title}
        </Text>
        <Text numberOfLines={1} style={styles.rowDetail}>
          {detail}
        </Text>
      </View>
      <Text style={styles.rowAmount}>{amount}</Text>
    </Pressable>
  )
}

function EmptyState({
  message,
  action,
  onAction,
}: {
  message: string
  action?: string
  onAction: () => void
}) {
  return (
    <View style={styles.empty}>
      <Feather color={colors.textSecondary} name="search" size={28} />
      <Text style={styles.emptyText}>{message}</Text>
      {action ? (
        <Pressable accessibilityRole="button" hitSlop={8} onPress={onAction}>
          <Text style={styles.emptyAction}>{action}</Text>
        </Pressable>
      ) : null}
    </View>
  )
}

function ResultsSkeleton() {
  return (
    <SkeletonGroup label="Đang tìm" style={styles.skeleton}>
      <Skeleton height={14} width="35%" />
      {[0, 1, 2, 3, 4].map((index) => (
        <View key={index} style={styles.skeletonRow}>
          <Skeleton height={44} radius={12} width={44} />
          <View style={styles.rowText}>
            <Skeleton height={14} width="70%" />
            <Skeleton height={12} width="45%" />
          </View>
          <Skeleton height={14} width={64} />
        </View>
      ))}
    </SkeletonGroup>
  )
}

const styles = StyleSheet.create({
  safe: { backgroundColor: colors.canvas, flex: 1 },
  flex: { flex: 1 },
  back: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 20,
    height: 40,
    justifyContent: 'center',
    width: 40,
  },
  searchField: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 20,
    flex: 1,
    flexDirection: 'row',
    gap: 8,
    height: 40,
    marginLeft: 10,
    paddingHorizontal: 14,
  },
  searchInput: { color: colors.text, flex: 1, fontFamily: fonts.regular, fontSize: 16 },
  chips: { gap: 8, paddingHorizontal: 16, paddingVertical: 8 },
  chip: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderColor: colors.line,
    borderRadius: 18,
    borderWidth: 1,
    flexDirection: 'row',
    gap: 6,
    minHeight: 36,
    paddingHorizontal: 14,
  },
  chipSelected: { backgroundColor: colors.text, borderColor: colors.text },
  chipText: { color: colors.text, fontFamily: fonts.medium, fontSize: 14 },
  chipTextSelected: { color: colors.card },
  summary: {
    color: colors.textSecondary,
    fontFamily: fonts.medium,
    fontSize: 14,
    paddingHorizontal: 16,
    paddingTop: 4,
  },
  dayHeader: {
    alignItems: 'baseline',
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingBottom: 6,
    paddingHorizontal: 16,
    paddingTop: 18,
  },
  dayLabel: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  dayTotal: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  row: {
    alignItems: 'center',
    backgroundColor: colors.card,
    flexDirection: 'row',
    gap: 12,
    marginHorizontal: 16,
    marginVertical: 3,
    minHeight: 64,
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 16,
  },
  thumb: { borderRadius: 12, height: 44, width: 44 },
  iconThumb: { alignItems: 'center', justifyContent: 'center' },
  rowText: { flex: 1, gap: 4 },
  rowTitle: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  rowDetail: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13 },
  rowAmount: { color: colors.text, fontFamily: fonts.amount, fontSize: 15 },
  pressed: { opacity: 0.7 },
  more: { marginVertical: 16 },
  empty: { alignItems: 'center', gap: 10, paddingHorizontal: 32, paddingTop: 64 },
  emptyText: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 15,
    lineHeight: 21,
    textAlign: 'center',
  },
  emptyAction: { color: colors.link, fontFamily: fonts.semibold, fontSize: 15 },
  skeleton: { gap: 10, paddingHorizontal: 16, paddingTop: 12 },
  skeletonRow: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 16,
    flexDirection: 'row',
    gap: 12,
    padding: 12,
  },
})
