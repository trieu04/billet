/**
 * Budget cycle arithmetic (BR-15, BR-16). Everything here is pure: callers pass the account
 * timezone and the current instant, so the rules are testable across timezones and DST.
 *
 * A local date is a `YYYY-MM-DD` string in the account timezone. A cycle key is `YYYY-MM`,
 * named after the month that holds most of the cycle's days.
 */

export const MIN_CYCLE_START_DAY = 1
export const MAX_CYCLE_START_DAY = 28

export type BudgetCycle = {
  /** Cycle key `YYYY-MM`: the month containing most of the cycle's days. */
  key: string
  startDay: number
  /** First local date of the cycle (inclusive). */
  startDate: string
  /** Last local date of the cycle (inclusive). */
  endDate: string
  /** First local date of the following cycle. */
  nextStartDate: string
}

export type TodayState = 'within' | 'near' | 'over'

export type TodayPace = {
  allowanceMinor: bigint
  state: TodayState
  /** How far today's spending is above the allowance; zero when it is not. */
  overMinor: bigint
}

type YearMonth = { year: number; month: number }

export function isValidCycleStartDay(value: number) {
  return Number.isInteger(value) && value >= MIN_CYCLE_START_DAY && value <= MAX_CYCLE_START_DAY
}

/** The cycle containing `localDate` when cycles start on `startDay`. */
export function cycleFor(localDate: string, startDay: number): BudgetCycle {
  assertStartDay(startDay)
  const { year, month, day } = parseLocalDate(localDate)
  const start = day >= startDay ? { year, month } : addMonths({ year, month }, -1)
  return buildCycle(start, startDay)
}

/** The cycle named `key` when cycles start on `startDay`. */
export function cycleByKey(key: string, startDay: number): BudgetCycle {
  assertStartDay(startDay)
  const named = parseCycleKey(key)
  return buildCycle(startDay <= 15 ? named : addMonths(named, -1), startDay)
}

export function shiftCycleKey(key: string, months: number) {
  return formatYearMonth(addMonths(parseCycleKey(key), months))
}

/** Calendar days from `from` to `to`; positive when `to` is later. */
export function daysBetween(from: string, to: string) {
  const a = parseLocalDate(from)
  const b = parseLocalDate(to)
  return Math.round(
    (Date.UTC(b.year, b.month - 1, b.day) - Date.UTC(a.year, a.month - 1, a.day)) / 86_400_000,
  )
}

export function addDays(localDate: string, days: number) {
  const { year, month, day } = parseLocalDate(localDate)
  return formatUtcDate(new Date(Date.UTC(year, month - 1, day + days)))
}

/** The local date of `instant` in `timeZone`. */
export function localDateOf(instant: Date, timeZone: string) {
  const parts = zonedParts(instant, timeZone)
  return `${parts.year}-${pad(parts.month)}-${pad(parts.day)}`
}

/**
 * The first instant of `localDate` in `timeZone`. When local midnight does not exist (a DST
 * transition at 00:00), this is the first instant that does.
 */
export function startOfLocalDay(localDate: string, timeZone: string) {
  const { year, month, day } = parseLocalDate(localDate)
  const wall = Date.UTC(year, month - 1, day)
  let instant = wall - offsetMs(wall, timeZone)
  instant = wall - offsetMs(instant, timeZone)
  const step = 15 * 60_000
  while (localDateOf(new Date(instant), timeZone) < localDate) instant += step
  while (localDateOf(new Date(instant - step), timeZone) === localDate) instant -= step
  return new Date(instant)
}

/**
 * The instant `localDate` reads `hour`:00 in `timeZone`. When that wall time falls in a DST gap,
 * this is the instant one offset step later.
 */
export function localTimeOn(localDate: string, hour: number, timeZone: string) {
  const { year, month, day } = parseLocalDate(localDate)
  const wall = Date.UTC(year, month - 1, day, hour)
  let instant = wall - offsetMs(wall, timeZone)
  instant = wall - offsetMs(instant, timeZone)
  return new Date(instant)
}

/**
 * Daily allowance for the cycle in progress (BR-16). It is fixed for the day: it depends only
 * on spending before today, so saving more today never lowers it.
 */
export function todayPace(input: {
  limitMinor: bigint
  spentBeforeTodayMinor: bigint
  spentTodayMinor: bigint
  daysLeft: number
}): TodayPace {
  if (input.daysLeft < 1) throw new RangeError('daysLeft must be at least 1')
  const remaining = input.limitMinor - input.spentBeforeTodayMinor
  const allowanceMinor = remaining > 0n ? remaining / BigInt(input.daysLeft) : 0n
  const spent = input.spentTodayMinor
  const overMinor = spent > allowanceMinor ? spent - allowanceMinor : 0n
  let state: TodayState
  if (remaining <= 0n || spent > allowanceMinor) state = 'over'
  else if (spent * 10n <= allowanceMinor * 8n) state = 'within'
  else state = 'near'
  return { allowanceMinor, state, overMinor }
}

function buildCycle(start: YearMonth, startDay: number): BudgetCycle {
  const next = addMonths(start, 1)
  const nextStartDate = `${formatYearMonth(next)}-${pad(startDay)}`
  return {
    key: formatYearMonth(startDay <= 15 ? start : next),
    startDay,
    startDate: `${formatYearMonth(start)}-${pad(startDay)}`,
    endDate: addDays(nextStartDate, -1),
    nextStartDate,
  }
}

function offsetMs(instant: number, timeZone: string) {
  const p = zonedParts(new Date(instant), timeZone)
  const wall = Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second)
  return wall - Math.floor(instant / 1000) * 1000
}

function zonedParts(instant: Date, timeZone: string) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(instant)
  const get = (type: Intl.DateTimeFormatPartTypes) =>
    Number(parts.find((part) => part.type === type)?.value)
  return {
    year: get('year'),
    month: get('month'),
    day: get('day'),
    hour: get('hour'),
    minute: get('minute'),
    second: get('second'),
  }
}

function parseLocalDate(value: string) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) throw new RangeError(`Invalid local date: ${value}`)
  const [year, month, day] = match.slice(1).map(Number)
  if (formatUtcDate(new Date(Date.UTC(year, month - 1, day))) !== value)
    throw new RangeError(`Invalid local date: ${value}`)
  return { year, month, day }
}

function parseCycleKey(value: string): YearMonth {
  const match = /^(\d{4})-(0[1-9]|1[0-2])$/.exec(value)
  if (!match) throw new RangeError(`Invalid cycle key: ${value}`)
  return { year: Number(match[1]), month: Number(match[2]) }
}

function assertStartDay(startDay: number) {
  if (!isValidCycleStartDay(startDay)) throw new RangeError(`Invalid cycle start day: ${startDay}`)
}

function addMonths({ year, month }: YearMonth, months: number): YearMonth {
  const index = year * 12 + month - 1 + months
  return { year: Math.floor(index / 12), month: (index % 12) + 1 }
}

function formatYearMonth({ year, month }: YearMonth) {
  return `${year}-${pad(month)}`
}

function formatUtcDate(date: Date) {
  return date.toISOString().slice(0, 10)
}

function pad(value: number) {
  return String(value).padStart(2, '0')
}
