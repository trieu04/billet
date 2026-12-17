import type { Expense } from '@/features/api/types'

export type JournalDay = {
  date: Date
  expenses: Expense[]
  key: string
  totalMinor: string
}

export function journalDayKey(value: string | Date) {
  const date = value instanceof Date ? value : new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

export function groupExpensesByDay(expenses: Expense[]): JournalDay[] {
  const groups = new Map<string, JournalDay>()
  for (const expense of expenses) {
    const key = journalDayKey(expense.occurredAt)
    const current = groups.get(key)
    if (current) {
      current.expenses.push(expense)
      current.totalMinor = (BigInt(current.totalMinor) + BigInt(expense.amountMinor)).toString()
    } else {
      groups.set(key, {
        date: new Date(expense.occurredAt),
        expenses: [expense],
        key,
        totalMinor: expense.amountMinor,
      })
    }
  }
  return [...groups.values()].sort((a, b) => b.date.getTime() - a.date.getTime())
}

export function formatJournalDay(date: Date, today = new Date()) {
  if (journalDayKey(date) === journalDayKey(today)) return 'Hôm nay'
  const yesterday = new Date(today)
  yesterday.setDate(yesterday.getDate() - 1)
  if (journalDayKey(date) === journalDayKey(yesterday)) return 'Hôm qua'
  return new Intl.DateTimeFormat('vi-VN', { weekday: 'long', day: 'numeric', month: 'numeric' })
    .format(date)
    .replace(/^./, (letter) => letter.toUpperCase())
}

/** Days the timeline always shows, counting today. */
export const recentJournalDays = 14

const dayKeyPattern = /^(\d{4})-(\d{2})-(\d{2})$/

/** Reads the calendar's `day` route param: a real, non-future local date, or nothing. */
export function parseJournalFocusDay(value: unknown, today = new Date()): string | null {
  if (typeof value !== 'string') return null
  const match = dayKeyPattern.exec(value)
  if (!match) return null
  const [year, month, day] = match.slice(1).map(Number)
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day)
    return null
  return value > journalDayKey(today) ? null : value
}

/** First local day the timeline loads: the recent window, stretched back to reach a focused day. */
export function journalWindowStartKey(todayKey: string, focusDay: string | null = null) {
  const start = startOfJournalDay(todayKey)
  start.setDate(start.getDate() - (recentJournalDays - 1))
  const recentKey = journalDayKey(start)
  return focusDay && focusDay < recentKey ? focusDay : recentKey
}

export function startOfJournalDay(key: string) {
  const [year, month, day] = key.split('-').map(Number)
  return new Date(year, month - 1, day)
}

/** Keeps a focused day on the timeline, as an empty shelf in date order when it has no moments. */
export function withFocusedDay(groups: JournalDay[], focusDay: string | null): JournalDay[] {
  if (!focusDay || groups.some((group) => group.key === focusDay)) return groups
  const date = startOfJournalDay(focusDay)
  date.setHours(12)
  const emptyDay: JournalDay = { date, expenses: [], key: focusDay, totalMinor: '0' }
  const index = groups.findIndex((group) => group.key < focusDay)
  return index === -1
    ? [...groups, emptyDay]
    : [...groups.slice(0, index), emptyDay, ...groups.slice(index)]
}
