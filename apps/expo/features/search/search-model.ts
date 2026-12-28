import { formatMoney } from '../api/format'
import type { Expense } from '@/features/api/types'

export type SearchPeriod = 'this-month' | 'last-month' | '30-days' | 'custom'
export type MediaFilter = 'with' | 'without'

export type SearchFilters = {
  q: string
  period: SearchPeriod | null
  /** Local dates `YYYY-MM-DD`, inclusive; only for the `custom` period. */
  from: string | null
  to: string | null
  categoryIds: string[]
  merchantKey: string | null
  /** Display name of `merchantKey`, kept in the URL so the chip reads well after going back. */
  merchantName: string | null
  /** Whole amounts as typed digits; the API filters on minor units. */
  minAmount: string | null
  maxAmount: string | null
  media: MediaFilter | null
}

export const emptyFilters: SearchFilters = {
  q: '',
  period: null,
  from: null,
  to: null,
  categoryIds: [],
  merchantKey: null,
  merchantName: null,
  minAmount: null,
  maxAmount: null,
  media: null,
}

export const periodOptions: { value: SearchPeriod; label: string }[] = [
  { value: 'this-month', label: 'Tháng này' },
  { value: 'last-month', label: 'Tháng trước' },
  { value: '30-days', label: '30 ngày' },
  { value: 'custom', label: 'Chọn ngày…' },
]

type RouteParams = Record<string, string | string[] | undefined>

const LOCAL_DATE = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/
const DIGITS = /^\d{1,15}$/

function single(value: string | string[] | undefined): string | null {
  const text = Array.isArray(value) ? value[0] : value
  return text?.trim() ? text.trim() : null
}

/** Reads filters back from the screen URL; anything malformed is dropped. */
export function filtersFromParams(params: RouteParams): SearchFilters {
  const period = single(params.period)
  const media = single(params.media)
  const from = single(params.from)
  const to = single(params.to)
  const isPeriod = periodOptions.some((option) => option.value === period)
  const custom = period === 'custom' && from && to && LOCAL_DATE.test(from) && LOCAL_DATE.test(to)
  const minAmount = single(params.min)
  const maxAmount = single(params.max)
  const merchantKey = single(params.merchant)
  return {
    q: single(params.q) ?? '',
    period: isPeriod && (period !== 'custom' || custom) ? (period as SearchPeriod) : null,
    from: custom ? from : null,
    to: custom ? to : null,
    categoryIds: (single(params.category) ?? '')
      .split(',')
      .filter((id) => /^[1-9]\d{0,18}$/.test(id)),
    merchantKey,
    merchantName: merchantKey ? single(params.merchantName) : null,
    minAmount: minAmount && DIGITS.test(minAmount) ? minAmount : null,
    maxAmount: maxAmount && DIGITS.test(maxAmount) ? maxAmount : null,
    media: media === 'with' || media === 'without' ? media : null,
  }
}

/** Filters as screen URL params; empty filters are cleared so the URL stays short. */
export function filtersToParams(filters: SearchFilters): Record<string, string | undefined> {
  const custom = filters.period === 'custom'
  return {
    q: filters.q.trim() || undefined,
    period: filters.period ?? undefined,
    from: custom ? (filters.from ?? undefined) : undefined,
    to: custom ? (filters.to ?? undefined) : undefined,
    category: filters.categoryIds.length ? filters.categoryIds.join(',') : undefined,
    merchant: filters.merchantKey ?? undefined,
    merchantName: filters.merchantKey ? (filters.merchantName ?? undefined) : undefined,
    min: filters.minAmount ?? undefined,
    max: filters.maxAmount ?? undefined,
    media: filters.media ?? undefined,
  }
}

function startOfDay(year: number, month: number, day: number) {
  return new Date(year, month, day, 0, 0, 0, 0)
}

function parseLocalDate(value: string) {
  const [year, month, day] = value.split('-').map(Number)
  return startOfDay(year, month - 1, day)
}

/** Half-open local range `[from, to)` of a period, or null for all time. */
export function periodRange(
  filters: Pick<SearchFilters, 'period' | 'from' | 'to'>,
  now: Date,
): { from: Date; to: Date } | null {
  const year = now.getFullYear()
  const month = now.getMonth()
  switch (filters.period) {
    case 'this-month':
      return { from: startOfDay(year, month, 1), to: startOfDay(year, month + 1, 1) }
    case 'last-month':
      return { from: startOfDay(year, month - 1, 1), to: startOfDay(year, month, 1) }
    case '30-days':
      return {
        from: startOfDay(year, month, now.getDate() - 29),
        to: startOfDay(year, month, now.getDate() + 1),
      }
    case 'custom': {
      if (!filters.from || !filters.to) return null
      const [first, last] = [filters.from, filters.to].sort()
      const end = parseLocalDate(last)
      return {
        from: parseLocalDate(first),
        to: startOfDay(end.getFullYear(), end.getMonth(), end.getDate() + 1),
      }
    }
    default:
      return null
  }
}

/** `GET /expenses` query for the filters. Amounts are whole VND, so minor equals major. */
export function expenseQuery(
  filters: SearchFilters,
  now: Date,
  page: { limit: number; cursor?: string | null },
): URLSearchParams {
  const query = new URLSearchParams({ limit: String(page.limit) })
  const range = periodRange(filters, now)
  if (range) {
    query.set('from', range.from.toISOString())
    query.set('to', range.to.toISOString())
  }
  if (filters.q.trim()) query.set('q', filters.q.trim().slice(0, 100))
  for (const id of filters.categoryIds) query.append('categoryId', id)
  if (filters.merchantKey) query.set('merchantKey', filters.merchantKey)
  if (filters.minAmount) query.set('minAmountMinor', filters.minAmount)
  if (filters.maxAmount) query.set('maxAmountMinor', filters.maxAmount)
  if (filters.media) query.set('hasMedia', filters.media === 'with' ? 'true' : 'false')
  if (page.cursor) query.set('cursor', page.cursor)
  return query
}

/** Filter groups set in the filter sheet, for the "Lọc" badge. Text and period are visible already. */
export function activeFilterCount(filters: SearchFilters): number {
  return [
    filters.categoryIds.length > 0,
    filters.merchantKey !== null,
    filters.minAmount !== null || filters.maxAmount !== null,
    filters.media !== null,
  ].filter(Boolean).length
}

export function hasAnyFilter(filters: SearchFilters): boolean {
  return filters.q.trim() !== '' || filters.period !== null || activeFilterCount(filters) > 0
}

/** Short amount for buttons: `1,2tr`, `680k`, else the full app format. */
export function formatCompactMoney(amountMinor: string, currency: string): string {
  const amount = Number(amountMinor)
  if (currency !== 'VND' || !Number.isSafeInteger(amount)) return formatMoney(amountMinor, currency)
  const trim = (value: number) => value.toFixed(1).replace(/\.0$/, '').replace('.', ',')
  if (amount >= 1_000_000) return `${trim(amount / 1_000_000)}tr`
  if (amount >= 1_000) return `${Math.round(amount / 1_000)}k`
  return formatMoney(amountMinor, currency)
}

type Totals = { currency: string; totalMinor: string; count: number }[]

/** Label and state of the filter sheet's main button. */
export function resultButton(
  totals: Totals | null,
  amountsHidden = false,
): { label: string; disabled: boolean } {
  if (!totals) return { label: 'Đang đếm…', disabled: true }
  const count = totals.reduce((sum, row) => sum + row.count, 0)
  if (count === 0) return { label: 'Không có khoản nào', disabled: true }
  const amount =
    totals.length === 1 && !amountsHidden
      ? ` · ${formatCompactMoney(totals[0].totalMinor, totals[0].currency)}`
      : ''
  return { label: `Xem ${count} khoản${amount}`, disabled: false }
}

export type DayGroup = {
  date: string
  label: string
  /** Day total; one entry per currency. */
  totals: { currency: string; totalMinor: string }[]
  expenses: Expense[]
}

function localDateKey(date: Date) {
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

const WEEKDAYS = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7']

export function dayLabel(date: string, now: Date): string {
  const day = parseLocalDate(date)
  const today = localDateKey(now)
  const yesterday = localDateKey(startOfDay(now.getFullYear(), now.getMonth(), now.getDate() - 1))
  if (date === today) return 'Hôm nay'
  if (date === yesterday) return 'Hôm qua'
  const base = `${WEEKDAYS[day.getDay()]}, ${day.getDate()}/${day.getMonth() + 1}`
  return day.getFullYear() === now.getFullYear() ? base : `${base}/${day.getFullYear()}`
}

/** Results grouped by local day, newest first, keeping the API order inside each day. */
export function groupByDay(expenses: Expense[], now: Date): DayGroup[] {
  const groups = new Map<string, DayGroup>()
  for (const expense of expenses) {
    const date = localDateKey(new Date(expense.occurredAt))
    let group = groups.get(date)
    if (!group) {
      group = { date, label: dayLabel(date, now), totals: [], expenses: [] }
      groups.set(date, group)
    }
    group.expenses.push(expense)
    const total = group.totals.find((row) => row.currency === expense.currency)
    if (total)
      total.totalMinor = (BigInt(total.totalMinor) + BigInt(expense.amountMinor)).toString()
    else group.totals.push({ currency: expense.currency, totalMinor: expense.amountMinor })
  }
  return [...groups.values()]
}

/** Digits of an amount field, without separators; empty means no bound. */
export function amountInput(text: string): string | null {
  const digits = text
    .replace(/\D/g, '')
    .replace(/^0+(?=\d)/, '')
    .slice(0, 15)
  return digits ? digits : null
}

/** Days of the month grid for the custom range picker, Monday first; null pads the first week. */
export function monthGrid(year: number, month: number): (string | null)[] {
  const first = startOfDay(year, month, 1)
  const lead = (first.getDay() + 6) % 7
  const days = startOfDay(year, month + 1, 0).getDate()
  return [
    ...Array.from({ length: lead }, () => null),
    ...Array.from({ length: days }, (_, index) => localDateKey(startOfDay(year, month, index + 1))),
  ]
}

export { localDateKey }
