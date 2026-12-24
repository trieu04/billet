import { Feather } from '@expo/vector-icons'
import { LinearGradient } from 'expo-linear-gradient'
import { router } from 'expo-router'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  type LayoutChangeEvent,
  Pressable,
  ScrollView,
  type ScrollViewInstance,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native'
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context'

import { AuthenticatedImage } from '@/features/api/authenticated-image'
import { apiRequest } from '@/features/api/client'
import { localDate, localMonth } from '@/features/api/format'
import type { BudgetCycle, Calendar, CalendarHistory } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import { useSession } from '@/features/auth/session'
import { useBudgetOverview } from '@/features/budget'
import { spokenAmounts } from '@/features/ui/money-display'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { headerHeight, weekdayBarHeight } from '@/features/ui/header-metrics'
import { expenseThumbnailAspectRatio } from '@/features/ui/media'
import { AnimatedPressable } from '@/features/ui/motion'
import { Skeleton, SkeletonGroup } from '@/features/ui/skeleton'
import { colors, fonts } from '@/features/ui/theme'
import {
  buildCalendar,
  type CalendarDayModel as Day,
  type CalendarPhoto,
  defaultCalendarSelection,
  resolveCalendarPress,
  timelineParams,
} from './calendar-model'

const heat = ['#F6CDB9', '#EFA282', '#E36A55', '#C93A3A', '#8F1D24']
const todayKey = localDate()

export function CalendarScreen() {
  const { token } = useSession()
  const { format } = useMoneyVisibility()
  const currentMonth = localMonth()
  const timezone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Ho_Chi_Minh'
  const { width } = useWindowDimensions()
  const insets = useSafeAreaInsets()
  const pinnedTop = headerHeight(insets.top)
  const boardWidth = Math.min(width - 32, 430)
  const scrollRef = useRef<ScrollViewInstance>(null)
  const positionedAtCurrentMonth = useRef(false)
  const [contentHeight, setContentHeight] = useState(0)
  const [viewportHeight, setViewportHeight] = useState(0)
  const load = useCallback(
    (token: string) =>
      apiRequest<CalendarHistory>(
        `/expenses/calendar/history?throughMonth=${currentMonth}&currency=VND&timezone=${encodeURIComponent(timezone)}`,
        { token },
      ),
    [currentMonth, timezone],
  )
  const { data, error, loading, refresh } = useApiResource(load)
  // The grid stays on calendar months; with a cycle start day other than 1, the days of the cycle
  // in progress get a pale band so its bounds show (F1).
  const { data: overview } = useBudgetOverview()
  const cycle = overview?.budget.cycle
  const cycleRange = cycle && cycle.startDay !== 1 ? cycle : null
  const calendars = useMemo(() => data?.months ?? [], [data?.months])
  const daysByMonth = useMemo(
    () => calendars.map((calendar) => buildCalendar(calendar.month, calendar)),
    [calendars],
  )
  const allDays = useMemo(() => daysByMonth.flat(), [daysByMonth])
  const currentDays = daysByMonth.at(-1) ?? []
  const [selectedDate, setSelectedDate] = useState<string | null>(null)
  const selected =
    allDays.find((day) => day.date === selectedDate) ??
    defaultCalendarSelection(currentDays, todayKey)
  const selectedKey = selected?.date ?? null
  const currency = calendars.at(-1)?.currency ?? 'VND'
  const openTimeline = (date: string) => {
    router.navigate({ pathname: '/', params: timelineParams(date) })
  }
  const pressDay = (day: Day) => {
    const action = resolveCalendarPress(day, selectedKey)
    if (action === 'select' && day.date) setSelectedDate(day.date)
    else if (action === 'open' && day.date) openTimeline(day.date)
  }

  useEffect(() => {
    positionedAtCurrentMonth.current = false
  }, [data])

  useEffect(() => {
    if (
      !calendars.length ||
      !contentHeight ||
      !viewportHeight ||
      contentHeight <= viewportHeight ||
      positionedAtCurrentMonth.current
    )
      return
    scrollRef.current?.scrollTo({
      animated: false,
      y: Math.max(0, contentHeight - viewportHeight),
    })
    positionedAtCurrentMonth.current = true
  }, [calendars.length, contentHeight, viewportHeight])

  return (
    <SafeAreaView edges={[]} style={styles.safe}>
      <ScrollView
        accessibilityLabel="Các tháng trong nhật ký"
        contentContainerStyle={[styles.monthsContent, { paddingTop: pinnedTop + weekdayBarHeight }]}
        contentInsetAdjustmentBehavior="never"
        onContentSizeChange={(_width, height) => setContentHeight(height)}
        onLayout={(event: LayoutChangeEvent) => setViewportHeight(event.nativeEvent.layout.height)}
        ref={scrollRef}
        showsVerticalScrollIndicator={false}
        style={styles.monthsViewport}
      >
        {loading && !calendars.length ? <CalendarSkeleton /> : null}
        {error ? (
          <Pressable
            accessibilityRole="button"
            onPress={() => void refresh()}
            style={styles.errorBox}
          >
            <Text style={styles.error}>{error} · Chạm để thử lại</Text>
          </Pressable>
        ) : null}
        {calendars.map((calendar, index) => (
          <MonthBoard
            calendar={calendar}
            days={daysByMonth[index] ?? []}
            key={calendar.month}
            cycle={cycleRange}
            onPressDay={pressDay}
            selectedDate={selectedKey}
            token={token}
          />
        ))}
      </ScrollView>

      {!loading && !error ? (
        <AnimatedPressable
          accessibilityHint="Mở dòng thời gian tại ngày này"
          accessibilityLabel={spokenAmounts(
            `${formatSelectedDate(selectedKey ?? undefined)}, ${
              selected?.count ? `${selected.count} khoản` : 'chưa có khoản chi'
            }, tổng ${format(selected?.totalMinor ?? '0', currency)}`,
          )}
          accessibilityRole="button"
          disabled={!selectedKey}
          onPress={() => selectedKey && openTimeline(selectedKey)}
          style={[styles.summary, { left: (width - boardWidth) / 2, width: boardWidth }]}
        >
          {selected?.photos ? (
            <PhotoStack photos={selected.photos} summary token={token} />
          ) : (
            <View style={styles.summaryEmptyIcon}>
              <Feather color={colors.textSecondary} name="calendar" size={18} />
            </View>
          )}
          <View style={styles.summaryCopy}>
            <Text numberOfLines={1} style={styles.summaryDate}>
              {formatSelectedDate(selectedKey ?? undefined)}
            </Text>
            <Text numberOfLines={1} style={styles.summaryCount}>
              {selected?.count ? `${selected.count} khoản · ` : 'Chưa có khoản chi · '}
              <Text style={styles.summaryLink}>Xem dòng thời gian</Text>
            </Text>
          </View>
          <Text style={styles.summaryAmount}>{format(selected?.totalMinor ?? '0', currency)}</Text>
          <Feather color={colors.link} name="chevron-right" size={18} />
        </AnimatedPressable>
      ) : null}
    </SafeAreaView>
  )
}

function MonthBoard({
  calendar,
  cycle,
  days,
  onPressDay,
  selectedDate,
  token,
}: {
  calendar: Calendar
  cycle: Pick<BudgetCycle, 'startDate' | 'endDate'> | null
  days: Day[]
  onPressDay: (day: Day) => void
  selectedDate: string | null
  token: string | null
}) {
  const { format } = useMoneyVisibility()
  const [year, monthNumber] = calendar.month.split('-').map(Number)
  const inCycle = (date: string | null | undefined) =>
    Boolean(cycle && date && date >= cycle.startDate && date <= cycle.endDate)
  const showsCycle = days.some((day) => inCycle(day.date))
  return (
    <View style={styles.monthBoard}>
      <View style={styles.monthHeader}>
        <View>
          <Text style={styles.month}>
            Tháng {monthNumber}, {year}
          </Text>
          {showsCycle && cycle ? (
            <Text style={styles.cycleNote}>Kỳ ngân sách {cycleSpan(cycle)}</Text>
          ) : null}
        </View>
        <Text
          accessibilityLabel={spokenAmounts(format(calendar.totalMinor, calendar.currency))}
          style={styles.monthTotal}
        >
          {format(calendar.totalMinor, calendar.currency)}
        </Text>
      </View>
      <View style={styles.days}>
        {chunkWeeks(days).map((week, weekIndex) => (
          <View key={weekIndex} style={styles.week}>
            {week.map((day, dayIndex) => (
              <MomentCell
                data={day}
                inCycle={inCycle(day.date)}
                key={day.date ?? `${calendar.month}-blank-${weekIndex}-${dayIndex}`}
                onPress={() => onPressDay(day)}
                selected={day.date === selectedDate}
                token={token}
              />
            ))}
          </View>
        ))}
      </View>
    </View>
  )
}

function MomentCell({
  data,
  inCycle,
  onPress,
  selected,
  token,
}: {
  data: Day
  inCycle: boolean
  onPress: () => void
  selected: boolean
  token: string | null
}) {
  const hasExpense = Boolean(data.photos?.length || data.count)
  const isDay = Boolean(data.day)
  const isSelectable = isDay && !data.future
  const isToday = data.date === todayKey
  const label = data.day
    ? `${isToday ? 'Hôm nay, ' : ''}Ngày ${data.day} tháng ${data.month}, ${data.future ? 'chưa tới' : data.count ? `${data.count} khoản` : 'chưa có khoản chi'}`
    : undefined

  return (
    <AnimatedPressable
      accessibilityHint={
        isSelectable
          ? selected
            ? 'Chạm lần nữa để mở dòng thời gian của ngày này'
            : 'Chọn ngày này'
          : undefined
      }
      accessibilityLabel={label}
      accessibilityRole={isSelectable ? 'button' : undefined}
      accessibilityState={{ disabled: !isSelectable, selected }}
      disabled={!isSelectable}
      onPress={onPress}
      pressedScale={isSelectable ? 0.94 : 1}
      style={[
        styles.dayCell,
        data.future && styles.futureDay,
        // The cycle tint wins over the future fill; the future opacity still fades days to come.
        inCycle && styles.cycleDay,
        selected && styles.selectedDay,
      ]}
    >
      {data.photos ? <PhotoStack photos={data.photos} token={token} /> : null}
      {isSelectable && !hasExpense ? (
        <View
          style={[
            styles.emptyDayDot,
            isToday && styles.todayEmptyDayDot,
            selected && styles.selectedEmptyDayDot,
          ]}
        />
      ) : null}
      {selected ? (
        <View pointerEvents="none" style={styles.openBadge}>
          <Feather color={colors.card} name="arrow-up-right" size={9} />
        </View>
      ) : null}
      <View style={styles.dotModule}>
        {data.dots?.length ? (
          <View style={styles.expenseDots}>
            {data.dots.slice(0, 5).map((level, index) => (
              <View
                key={`${level}-${index}`}
                style={[
                  styles.expenseDot,
                  {
                    backgroundColor: heat[level - 1],
                    marginLeft: index ? -4 : 0,
                    width: `${Math.min(20, 90 / Math.min(data.dots!.length, 5))}%`,
                    zIndex: index,
                  },
                ]}
              />
            ))}
          </View>
        ) : null}
      </View>
    </AnimatedPressable>
  )
}

function PhotoStack({
  photos,
  summary = false,
  token,
}: {
  photos: readonly CalendarPhoto[]
  summary?: boolean
  token: string | null
}) {
  if (summary) {
    return (
      <View style={styles.summaryPhotos}>
        {photos.slice(0, 4).map((photo, index) => {
          const style = [styles.summaryPhoto, { left: index * 10 }]
          return photo.mediaAssetId && token ? (
            <AuthenticatedImage
              accessibilityLabel="Ảnh khoản chi"
              fallback={<LinearGradient colors={photo.gradient} style={style} />}
              key={photo.mediaAssetId}
              mediaAssetId={photo.mediaAssetId}
              style={style}
              token={token}
            />
          ) : (
            <LinearGradient colors={photo.gradient} key={index} style={style} />
          )
        })}
      </View>
    )
  }

  const visiblePhotos = photos.slice(0, 2)
  const isSinglePhoto = visiblePhotos.length === 1
  return (
    <View
      style={[
        styles.photoStack,
        isSinglePhoto ? styles.singlePhotoStack : styles.layeredPhotoStack,
      ]}
    >
      {visiblePhotos.map((photo, index) => {
        const style = [
          styles.calendarPhoto,
          isSinglePhoto ? styles.singleCalendarPhoto : styles.layeredCalendarPhoto,
          styles.stackedPhoto,
          {
            left: index * 6,
            zIndex: index,
          },
        ]
        return photo.mediaAssetId && token ? (
          <AuthenticatedImage
            accessibilityLabel="Ảnh khoản chi"
            fallback={<LinearGradient colors={photo.gradient} end={{ x: 1, y: 1 }} style={style} />}
            key={photo.mediaAssetId}
            mediaAssetId={photo.mediaAssetId}
            style={style}
            token={token}
          />
        ) : (
          <LinearGradient colors={photo.gradient} end={{ x: 1, y: 1 }} key={index} style={style} />
        )
      })}
    </View>
  )
}

/** A month board's shape while the calendar loads. */
function CalendarSkeleton() {
  return (
    <SkeletonGroup label="Đang tải lịch" style={styles.monthBoard}>
      <View style={styles.monthHeader}>
        <Skeleton height={20} width={130} />
        <Skeleton height={20} width={70} />
      </View>
      <View style={styles.days}>
        {Array.from({ length: 5 }, (_, week) => (
          <View key={week} style={styles.week}>
            {Array.from({ length: 7 }, (_, day) => (
              <Skeleton height="auto" key={day} style={styles.dayCell} width="auto" />
            ))}
          </View>
        ))}
      </View>
    </SkeletonGroup>
  )
}

function chunkWeeks(days: Day[]) {
  return Array.from({ length: Math.ceil(days.length / 7) }, (_, index) =>
    days.slice(index * 7, index * 7 + 7),
  )
}

function formatSelectedDate(date?: string) {
  if (!date) return 'Tháng này'
  if (date === todayKey) return 'Hôm nay'
  const value = new Date(`${date}T12:00:00`)
  const weekday = value.toLocaleDateString('vi-VN', { weekday: 'long' })
  return `${weekday.slice(0, 1).toUpperCase()}${weekday.slice(1)}, ${value.getDate()}/${value.getMonth() + 1}`
}

const styles = StyleSheet.create({
  cycleDay: { backgroundColor: 'rgba(207, 224, 200, 0.45)', borderRadius: 10 },
  cycleNote: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 12 },
  dayCell: { aspectRatio: 0.92, flex: 1, minWidth: 0, position: 'relative' },
  days: { gap: 6, paddingBottom: 12, paddingHorizontal: 12, paddingTop: 10 },
  emptyDayDot: {
    backgroundColor: '#CFC7BB',
    borderRadius: 5,
    height: 10,
    left: '50%',
    marginLeft: -5,
    marginTop: -5,
    opacity: 0.58,
    position: 'absolute',
    top: '39.0625%',
    width: 10,
  },
  error: { color: '#B3433C', fontFamily: fonts.medium, padding: 8, textAlign: 'center' },
  errorBox: { marginVertical: 20 },
  expenseDot: {
    aspectRatio: 1,
    borderColor: colors.card,
    borderRadius: 999,
    borderWidth: 1,
    maxWidth: 9,
  },
  expenseDots: {
    alignItems: 'center',
    flexDirection: 'row',
    height: '100%',
    justifyContent: 'center',
    width: '100%',
  },
  dotModule: {
    alignItems: 'center',
    justifyContent: 'center',
    position: 'absolute',
    bottom: 0,
    left: 0,
    width: '100%',
  },
  futureDay: { backgroundColor: '#E9E2D7', borderRadius: 10, opacity: 0.72 },
  month: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  monthBoard: {
    alignSelf: 'center',
    backgroundColor: colors.card,
    borderRadius: 28,
    maxWidth: 430,
    overflow: 'hidden',
    shadowColor: '#5A3C1E',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.06,
    shadowRadius: 18,
    width: '100%',
  },
  monthHeader: {
    alignItems: 'center',
    backgroundColor: colors.peachSoft,
    flexDirection: 'row',
    height: 54,
    justifyContent: 'space-between',
    paddingHorizontal: 18,
  },
  monthsContent: {
    gap: 18,
    paddingBottom: 184,
    paddingHorizontal: 16,
  },
  monthsViewport: { flex: 1 },
  monthTotal: { color: colors.text, fontFamily: fonts.amount, fontSize: 15 },
  photoStack: { alignSelf: 'center', height: 38, position: 'relative' },
  layeredPhotoStack: { width: 41 },
  safe: { backgroundColor: colors.canvas, flex: 1 },
  openBadge: {
    alignItems: 'center',
    backgroundColor: colors.link,
    borderColor: colors.card,
    borderRadius: 8,
    borderWidth: 1.5,
    height: 16,
    justifyContent: 'center',
    position: 'absolute',
    right: -4,
    top: -4,
    width: 16,
    zIndex: 10,
  },
  selectedDay: {
    backgroundColor: colors.chip,
    borderRadius: 10,
    outlineColor: colors.link,
    outlineWidth: 1.5,
  },
  selectedEmptyDayDot: { backgroundColor: colors.link, opacity: 1 },
  todayEmptyDayDot: { backgroundColor: colors.peach, opacity: 1 },
  calendarPhoto: {
    borderRadius: 9,
    height: 38,
    position: 'absolute',
  },
  layeredCalendarPhoto: { width: 36 },
  singleCalendarPhoto: { width: 38 },
  singlePhotoStack: { width: 38 },
  stackedPhoto: {
    borderColor: colors.card,
    borderWidth: 1.5,
  },
  summary: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 22,
    bottom: 102,
    flexDirection: 'row',
    gap: 12,
    height: 60,
    paddingHorizontal: 16,
    position: 'absolute',
    shadowColor: '#5A3C1E',
    shadowOffset: { width: 0, height: 6 },
    shadowOpacity: 0.1,
    shadowRadius: 20,
  },
  summaryAmount: { color: colors.text, fontFamily: fonts.amount, fontSize: 19 },
  summaryCopy: { flex: 1 },
  summaryCount: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13 },
  summaryDate: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  summaryEmptyIcon: {
    alignItems: 'center',
    backgroundColor: colors.chip,
    borderRadius: 10,
    height: 36,
    justifyContent: 'center',
    width: 36,
  },
  summaryLink: { color: colors.link, fontFamily: fonts.medium },
  summaryPhoto: {
    borderColor: colors.card,
    borderRadius: 8,
    borderWidth: 2,
    aspectRatio: expenseThumbnailAspectRatio,
    position: 'absolute',
    top: 0,
    width: 32,
  },
  summaryPhotos: { height: 36, position: 'relative', width: 52 },
  week: { flexDirection: 'row', gap: 5 },
})

/** `27/11 – 26/12`. */
function cycleSpan(cycle: Pick<BudgetCycle, 'startDate' | 'endDate'>) {
  const short = (date: string) => {
    const [, month, day] = date.split('-').map(Number)
    return `${day}/${month}`
  }
  return `${short(cycle.startDate)} – ${short(cycle.endDate)}`
}
