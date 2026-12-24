/**
 * Summary schedule rules (FR-28). Pure: callers pass the account timezone, cycle start day and
 * the current instant. Local dates are `YYYY-MM-DD` strings in the account timezone.
 */
import { addDays, cycleFor, localDateOf, localTimeOn } from '../budget/cycle'

export type SummaryKind = 'week' | 'cycle'

/** Local hour at which summaries go out. */
export const SUMMARY_HOUR = 9

/** A run more than this late (server down) is skipped instead of sent. */
export const MAX_RUN_DELAY_MS = 24 * 3_600_000

export type SummaryPeriod = {
  kind: SummaryKind
  /** Deduplication key part: ISO week `YYYY-Www` or cycle key `YYYY-MM`. */
  key: string
  /** First local date (inclusive). */
  startDate: string
  /** Last local date (inclusive). */
  endDate: string
  /** The period just before, for the comparison. */
  previousStartDate: string
  previousEndDate: string
}

export type SummaryRule = { timeZone: string; startDay: number }

/** The next instant after `after` at which a `kind` summary is due. */
export function nextSummaryRun(kind: SummaryKind, rule: SummaryRule, after: Date): Date {
  let date = localDateOf(after, rule.timeZone)
  for (let i = 0; i < 64; i++) {
    if (isRunDate(kind, date, rule.startDay)) {
      const at = localTimeOn(date, SUMMARY_HOUR, rule.timeZone)
      if (at > after) return at
    }
    date = addDays(date, 1)
  }
  throw new Error('Unable to calculate summary time')
}

/** Whether `localDate` is a day on which a `kind` summary goes out. */
export function isRunDate(kind: SummaryKind, localDate: string, startDay: number) {
  if (kind === 'week') return weekday(localDate) === 1
  return cycleFor(localDate, startDay).startDate === localDate
}

/**
 * The period a summary run on `runDate` covers: the week before a Monday, or the cycle that
 * closed the day before. Null when `runDate` is not a run day under the current rule, as after
 * a timezone or cycle start day change.
 */
export function summaryPeriod(
  kind: SummaryKind,
  runDate: string,
  startDay: number,
): SummaryPeriod | null {
  if (!isRunDate(kind, runDate, startDay)) return null
  if (kind === 'week') {
    const startDate = addDays(runDate, -7)
    return {
      kind,
      key: isoWeekKey(startDate),
      startDate,
      endDate: addDays(runDate, -1),
      previousStartDate: addDays(runDate, -14),
      previousEndDate: addDays(runDate, -8),
    }
  }
  const closed = cycleFor(addDays(runDate, -1), startDay)
  const previous = cycleFor(addDays(closed.startDate, -1), startDay)
  return {
    kind,
    key: closed.key,
    startDate: closed.startDate,
    endDate: closed.endDate,
    previousStartDate: previous.startDate,
    previousEndDate: previous.endDate,
  }
}

export function summaryDeduplicationKey(period: Pick<SummaryPeriod, 'kind' | 'key'>) {
  return `summary:${period.kind}:${period.key}`
}

/** ISO 8601 week of `localDate`, such as `2026-W51`. */
export function isoWeekKey(localDate: string) {
  const thursday = addDays(localDate, 4 - (weekday(localDate) || 7))
  const year = Number(thursday.slice(0, 4))
  const week = Math.floor(dayOfYear(thursday) / 7) + 1
  return `${year}-W${String(week).padStart(2, '0')}`
}

/** 0 = Sunday … 6 = Saturday. */
function weekday(localDate: string) {
  return new Date(`${localDate}T00:00:00Z`).getUTCDay()
}

/** 0-based day of the year. */
function dayOfYear(localDate: string) {
  const date = Date.parse(`${localDate}T00:00:00Z`)
  return Math.round((date - Date.parse(`${localDate.slice(0, 4)}-01-01T00:00:00Z`)) / 86_400_000)
}
