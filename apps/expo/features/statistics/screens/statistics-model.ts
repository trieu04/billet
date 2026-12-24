import { localDate, localMonth, startOfLocalDay } from '../../api/format'
import type { Budget, SpendingReport } from '../../api/types'

export type StatisticsPeriod = 'week' | 'month' | 'year'

export const statisticsPeriods: { key: StatisticsPeriod; label: string }[] = [
  { key: 'week', label: 'Tuần' },
  { key: 'month', label: 'Tháng' },
  { key: 'year', label: 'Năm' },
]

/** A calendar period the screen reports on. `offset` 0 is the period containing today. */
export type ReportWindow = {
  period: StatisticsPeriod
  offset: number
  /** First local day of the period. */
  start: Date
  /** Exclusive end of the whole period. */
  end: Date
  /** Exclusive end of the queried range: tomorrow for the current period. */
  to: Date
  /** Start of the previous period, which the report compares against. */
  compareFrom: Date
  /** Exclusive end of the comparison: as many days into the previous period as `to` is into this one. */
  compareTo: Date
  granularity: 'day' | 'month'
  isCurrent: boolean
  /** Budget cycle key (`YYYY-MM`) of a month period; null for weeks and years. */
  cycleKey: string | null
  /** Day of the month that budget cycles start on (BR-15); 1 means calendar months. */
  cycleStartDay: number
}

export type ChartBucket = {
  key: string
  /** Short axis label; empty when this bucket's label is skipped to avoid crowding. */
  axisLabel: string
  /** Full label for the readout and screen readers. */
  label: string
  amount: number
  count: number
  isCurrent: boolean
  isFuture: boolean
}

const weekdayShort = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7']
const weekdayLong = ['Chủ nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy']

function addDays(date: Date, days: number) {
  const value = new Date(date)
  value.setDate(value.getDate() + days)
  return value
}

function dayDifference(from: Date, to: Date) {
  return Math.round((startOfLocalDay(to).getTime() - startOfLocalDay(from).getTime()) / 86400000)
}

function minDate(a: Date, b: Date) {
  return a < b ? a : b
}

function normalizeCycleStartDay(value: number) {
  return Number.isInteger(value) && value >= 1 && value <= 28 ? value : 1
}

/**
 * Weeks start on Monday (BR-09). Months follow the budget cycle (BR-15): with `cycleStartDay`
 * 27, cycle 2026-12 runs from 27/11 to 26/12 and is named after the month holding most of its
 * days, as on the server. A current period ends tonight, and it is compared with the same number
 * of days from the start of the previous period.
 */
export type LinkedPeriod = { period: 'week' | 'month'; date: string | null }

/**
 * The period a link such as a summary notification asks for: `period=week|month`, and
 * optionally `date=YYYY-MM-DD`, a day inside it. Anything else opens the default view.
 */
export function linkedPeriod(params: { period?: unknown; date?: unknown }): LinkedPeriod | null {
  const { period, date } = params
  if (period !== 'week' && period !== 'month') return null
  const valid = typeof date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(date)
  return { period, date: valid && localDate(parseLocalDate(date)) === date ? date : null }
}

/**
 * Offset of the period holding `date` (`YYYY-MM-DD`), counted back from the one holding today,
 * as `reportWindow` takes it. A future date gives the current period.
 */
export function offsetForDate(
  period: StatisticsPeriod,
  date: string,
  today = new Date(),
  cycleStartDay = 1,
) {
  const target = parseLocalDate(date)
  const day = startOfLocalDay(today)
  let offset: number
  if (period === 'week') {
    const monday = (value: Date) => addDays(value, -((value.getDay() + 6) % 7))
    offset = Math.round(dayDifference(monday(day), monday(target)) / 7)
  } else if (period === 'month') {
    const startDay = normalizeCycleStartDay(cycleStartDay)
    const cycle = (value: Date) =>
      value.getFullYear() * 12 + value.getMonth() - (value.getDate() >= startDay ? 0 : 1)
    offset = cycle(target) - cycle(day)
  } else {
    offset = target.getFullYear() - day.getFullYear()
  }
  return Math.min(0, offset)
}

function parseLocalDate(value: string) {
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day)
}

export function reportWindow(
  period: StatisticsPeriod,
  offset = 0,
  today = new Date(),
  cycleStartDay = 1,
): ReportWindow {
  const day = startOfLocalDay(today)
  const step = Math.min(0, Math.trunc(offset))
  const startDay = normalizeCycleStartDay(cycleStartDay)
  let start: Date
  let end: Date
  let compareFrom: Date
  let cycleKey: string | null = null
  if (period === 'week') {
    start = addDays(day, -((day.getDay() + 6) % 7) + step * 7)
    end = addDays(start, 7)
    compareFrom = addDays(start, -7)
  } else if (period === 'month') {
    const month = day.getMonth() - (day.getDate() >= startDay ? 0 : 1) + step
    start = new Date(day.getFullYear(), month, startDay)
    end = new Date(start.getFullYear(), start.getMonth() + 1, startDay)
    compareFrom = new Date(start.getFullYear(), start.getMonth() - 1, startDay)
    cycleKey = localMonth(startDay <= 15 ? start : end)
  } else {
    start = new Date(day.getFullYear() + step, 0, 1)
    end = new Date(start.getFullYear() + 1, 0, 1)
    compareFrom = new Date(start.getFullYear() - 1, 0, 1)
  }
  const isCurrent = step === 0
  const to = isCurrent ? addDays(day, 1) : end
  const compareTo = !isCurrent
    ? start
    : minDate(
        period === 'year'
          ? new Date(to.getFullYear() - 1, to.getMonth(), to.getDate())
          : addDays(compareFrom, dayDifference(start, to)),
        start,
      )
  return {
    period,
    offset: step,
    start,
    end,
    to,
    compareFrom,
    compareTo,
    granularity: period === 'year' ? 'month' : 'day',
    isCurrent,
    cycleKey,
    cycleStartDay: startDay,
  }
}

export function reportQuery(range: ReportWindow, timezone: string, currency = 'VND') {
  return new URLSearchParams({
    from: range.start.toISOString(),
    to: range.to.toISOString(),
    compareFrom: range.compareFrom.toISOString(),
    compareTo: range.compareTo.toISOString(),
    currency,
    timezone,
    granularity: range.granularity,
  }).toString()
}

/** One bucket per day (week, month) or month (year), including days still ahead. */
export function chartBuckets(
  range: ReportWindow,
  series: SpendingReport['series'],
  today = new Date(),
): ChartBucket[] {
  const byKey = new Map(series.map((point) => [point.bucket, point]))
  const todayStart = startOfLocalDay(today)
  if (range.granularity === 'month') {
    return Array.from({ length: 12 }, (_, month) => {
      const date = new Date(range.start.getFullYear(), month, 1)
      const key = localMonth(date)
      const point = byKey.get(key)
      return {
        key,
        axisLabel: `T${month + 1}`,
        label: `Tháng ${month + 1}, ${date.getFullYear()}`,
        amount: Number(point?.totalMinor ?? 0),
        count: point?.count ?? 0,
        isCurrent: key === localMonth(todayStart),
        isFuture: date > todayStart,
      }
    })
  }
  const length = dayDifference(range.start, range.end)
  return Array.from({ length }, (_, index) => {
    const date = addDays(range.start, index)
    const key = localDate(date)
    const point = byKey.get(key)
    return {
      key,
      axisLabel:
        range.period === 'week'
          ? weekdayShort[date.getDay()]
          : index % 7 === 0
            ? String(date.getDate())
            : '',
      label: `${weekdayLong[date.getDay()]}, ${date.getDate()}/${date.getMonth() + 1}`,
      amount: Number(point?.totalMinor ?? 0),
      count: point?.count ?? 0,
      isCurrent: key === localDate(todayStart),
      isFuture: date > todayStart,
    }
  })
}

/** The bucket shown before the person picks one: today, else the busiest bucket, else the last one. */
export function defaultBucketKey(buckets: ChartBucket[]) {
  const current = buckets.find((bucket) => bucket.isCurrent)
  if (current) return current.key
  const peak = peakBucket(buckets)
  return peak?.key ?? buckets.at(-1)?.key ?? null
}

export function peakBucket(buckets: ChartBucket[]) {
  return buckets.reduce<ChartBucket | null>(
    (best, bucket) => (bucket.amount > (best?.amount ?? 0) ? bucket : best),
    null,
  )
}

function shortDate(date: Date, withYear: boolean) {
  return `${date.getDate()} thg ${date.getMonth() + 1}${withYear ? `, ${date.getFullYear()}` : ''}`
}

/** Absolute title plus a relative caption, such as “24 – 30 thg 11” and “Tuần này”. */
export function periodTitle(range: ReportWindow, today = new Date()) {
  const steps = -range.offset
  const thisYear = today.getFullYear()
  if (range.period === 'week') {
    const last = addDays(range.end, -1)
    const withYear = last.getFullYear() !== thisYear
    const title =
      range.start.getMonth() === last.getMonth()
        ? `${range.start.getDate()} – ${shortDate(last, withYear)}`
        : `${shortDate(range.start, range.start.getFullYear() !== last.getFullYear())} – ${shortDate(last, withYear)}`
    const caption = steps === 0 ? 'Tuần này' : steps === 1 ? 'Tuần trước' : `${steps} tuần trước`
    return { caption, title }
  }
  if (range.period === 'month') {
    const [year, month] = (range.cycleKey ?? localMonth(range.start)).split('-').map(Number)
    const title = `Tháng ${month}, ${year}`
    const relative =
      steps === 0 ? 'Tháng này' : steps === 1 ? 'Tháng trước' : `${steps} tháng trước`
    if (range.cycleStartDay === 1) return { caption: relative, title }
    const last = addDays(range.end, -1)
    const span = `${range.start.getDate()}/${range.start.getMonth() + 1} – ${last.getDate()}/${last.getMonth() + 1}`
    return { caption: `${relative} · ${span}`, title }
  }
  const caption = steps === 0 ? 'Năm nay' : steps === 1 ? 'Năm ngoái' : `${steps} năm trước`
  return { caption, title: `Năm ${range.start.getFullYear()}` }
}

export type ComparisonTone = 'up' | 'down' | 'flat' | 'none'

/** FR-12: say what the change is measured against, and never invent a percentage from zero. */
export function comparisonSummary(report: SpendingReport) {
  const { comparison } = report
  const last = new Date(new Date(comparison.to).getTime() - 1)
  const first = new Date(comparison.from)
  const withYear = first.getFullYear() !== last.getFullYear()
  const span = `${first.getDate()}/${first.getMonth() + 1}${withYear ? `/${first.getFullYear()}` : ''} – ${last.getDate()}/${last.getMonth() + 1}${withYear ? `/${last.getFullYear()}` : ''}`
  const detail = `so với ${span}`
  const change = comparison.changePercent
  if (change === null) {
    return {
      detail,
      text: Number(report.totalMinor) > 0 ? 'Kỳ trước chưa có chi tiêu' : 'Chưa có dữ liệu so sánh',
      tone: 'none' as ComparisonTone,
    }
  }
  const rounded = Math.round(change)
  if (rounded === 0) return { detail, text: 'Tương đương', tone: 'flat' as ComparisonTone }
  return {
    detail,
    text: `${rounded > 0 ? '↑' : '↓'} ${Math.abs(rounded)}%`,
    tone: (rounded > 0 ? 'up' : 'down') as ComparisonTone,
  }
}

/** Days the period has covered so far, counting today. */
export function elapsedDays(range: ReportWindow) {
  return Math.max(1, dayDifference(range.start, range.to))
}

export function periodDays(range: ReportWindow) {
  return dayDifference(range.start, range.end)
}

export function averageMinor(totalMinor: string, divisor: number) {
  const total = Number(totalMinor)
  if (!divisor || !Number.isFinite(total)) return '0'
  return String(Math.round(total / divisor))
}

/** Short amounts for chart annotations, such as “850k” or “1,2tr”. */
export function compactMoney(amount: number, currency = 'VND') {
  const trim = (value: number) =>
    (Math.round(value * 10) / 10).toString().replace('.', ',').replace(/,0$/, '')
  if (currency !== 'VND') return trim(amount / 100)
  if (amount >= 1_000_000_000) return `${trim(amount / 1_000_000_000)}tỷ`
  if (amount >= 999_500) return `${trim(amount / 1_000_000)}tr`
  if (amount >= 1_000) return `${Math.round(amount / 1_000)}k`
  return `${amount}₫`
}

export function formatInsightDay(value: string) {
  const [year, month, day] = value.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  return `${weekdayLong[date.getDay()]}, ${day}/${month}`
}

/** Share of the total, rounded for display. */
export function sharePercent(sharePercentValue: number | null) {
  return Math.round(sharePercentValue ?? 0)
}

export type BudgetTone = 'on' | 'ahead' | 'over'

function localDayNumber(value: string) {
  const [year, month, day] = value.split('-').map(Number)
  return Date.UTC(year, month - 1, day) / 86400000
}

/**
 * Pace of a budget cycle, from the server's own cycle bounds so it matches `spentMinor`.
 * A closed or future cycle has no pace.
 */
export function budgetPace(budget: Pick<Budget, 'cycle' | 'today'>) {
  if (!budget.today) return { daysLeft: 0, elapsedShare: null }
  const length = localDayNumber(budget.cycle.endDate) - localDayNumber(budget.cycle.startDate) + 1
  const daysLeft = Math.max(1, Math.min(length, budget.today.daysLeft))
  return { daysLeft, elapsedShare: length > 0 ? (length - daysLeft + 1) / length : null }
}

/** Short label of a cycle key, such as “tháng 12”. */
export function budgetMonthLabel(key: string) {
  return `tháng ${Number(key.slice(5, 7))}`
}

/** Spending against the limit; “ahead” means faster than the share of the month already gone. */
export function budgetStatus(spentMinor: string, limitMinor: string, elapsedShare: number | null) {
  const limit = Number(limitMinor)
  const ratio = limit > 0 ? Number(spentMinor) / limit : 0
  const tone: BudgetTone =
    ratio > 1 ? 'over' : elapsedShare !== null && ratio > elapsedShare + 0.05 ? 'ahead' : 'on'
  return { ratio, tone }
}

/**
 * Today's allowance to draw on a week chart (F2), when the week overlaps the cycle in progress
 * and that cycle has a limit; null otherwise.
 */
export function weekDailyLimit(
  range: Pick<ReportWindow, 'period' | 'start' | 'end'>,
  budget: Pick<Budget, 'cycle' | 'today'> | null | undefined,
) {
  if (range.period !== 'week' || !budget?.today?.allowanceMinor) return null
  const first = localDate(range.start)
  const last = localDate(addDays(range.end, -1))
  if (last < budget.cycle.startDate || first > budget.cycle.endDate) return null
  const allowance = Number(budget.today.allowanceMinor)
  return allowance > 0 ? allowance : null
}
