import type { Budget, BudgetCategoryLimit, BudgetCycle } from '../api/types'

/**
 * Title of a budget cycle (F1): "Tháng 12", or "Tháng 12 · 27/11 – 26/12" when cycles do not
 * start on the 1st.
 */
export function cycleLabel(cycle: Pick<BudgetCycle, 'key' | 'startDay' | 'startDate' | 'endDate'>) {
  const title = `Tháng ${Number(cycle.key.slice(5, 7))}`
  if (cycle.startDay === 1) return title
  return `${title} · ${shortDate(cycle.startDate)} – ${shortDate(cycle.endDate)}`
}

/** "Tháng 12: 27/11 – 26/12": the cycle a start day gives for `today`, to preview a change. */
export function cyclePreview(startDay: number, today = new Date()) {
  const day = Math.min(28, Math.max(1, Math.trunc(startDay)))
  const monthIndex = today.getMonth() - (today.getDate() >= day ? 0 : 1)
  const start = new Date(today.getFullYear(), monthIndex, day)
  const next = new Date(start.getFullYear(), start.getMonth() + 1, day)
  const end = new Date(next.getFullYear(), next.getMonth(), next.getDate() - 1)
  const named = day <= 15 ? start : next
  const span = `${start.getDate()}/${start.getMonth() + 1} – ${end.getDate()}/${end.getMonth() + 1}`
  return `Tháng ${named.getMonth() + 1}: ${span}`
}

export type PaceTone = 'within' | 'near' | 'over' | 'overBudget'

export type PaceStrip = {
  tone: PaceTone
  /** Spent today, minor units. */
  spentMinor: string
  allowanceMinor: string
  /** How far today is above the allowance; zero when it is not. */
  overMinor: string
  daysLeft: number
  /** Today's spending against the allowance, 0–1, for the ring. */
  progress: number
  /** "tháng 12", for "Đã vượt ngân sách tháng 12". */
  monthLabel: string
}

/**
 * The "Nhịp hôm nay" strip (F2) for the cycle in progress, or null when there is nothing to
 * show: no limit, or not the current cycle.
 */
export function paceStrip(budget: Budget | null | undefined): PaceStrip | null {
  const today = budget?.today
  if (!budget?.isSet || !budget.limitMinor || !today || today.allowanceMinor === null) return null
  const left = Number(budget.limitMinor) - Number(today.spentBeforeTodayMinor)
  const allowance = Number(today.allowanceMinor)
  const spent = Number(today.spentMinor)
  const tone: PaceTone =
    left <= 0 ? 'overBudget' : (today.state ?? (spent > allowance ? 'over' : 'within'))
  return {
    tone,
    spentMinor: today.spentMinor,
    allowanceMinor: today.allowanceMinor,
    overMinor: today.overMinor ?? '0',
    daysLeft: today.daysLeft,
    progress: tone === 'overBudget' ? 1 : allowance > 0 ? Math.min(1, spent / allowance) : 1,
    monthLabel: `tháng ${Number(budget.month.slice(5, 7))}`,
  }
}

/** The strip's words, with `format` turning minor units into displayed money. */
export function paceStripText(strip: PaceStrip, format: (amountMinor: string) => string) {
  const spent = format(strip.spentMinor)
  const rate = `${format(strip.allowanceMinor)}/ngày`
  const days = `còn ${strip.daysLeft} ngày`
  switch (strip.tone) {
    case 'overBudget':
      return {
        title: `Đã vượt ngân sách ${strip.monthLabel}`,
        detail: `Hôm nay ${spent} · ${days}`,
        spoken: `Đã vượt ngân sách ${strip.monthLabel}. Hôm nay đã chi ${spent}, ${days}.`,
      }
    case 'over':
      return {
        title: `Hôm nay ${spent}`,
        detail: `Vượt ${format(strip.overMinor)} · mức ${rate}`,
        spoken: `Hôm nay đã chi ${spent}, vượt ${format(strip.overMinor)} so với mức ${format(strip.allowanceMinor)} mỗi ngày, ${days}.`,
      }
    default:
      return {
        title: `Hôm nay ${spent}`,
        detail: `Mức ${rate} · ${days}`,
        spoken: `Hôm nay đã chi ${spent}, ${strip.tone === 'near' ? 'gần chạm' : 'trong'} mức ${format(strip.allowanceMinor)} mỗi ngày, ${days}.`,
      }
  }
}

export type CategoryLimitTone = 'within' | 'near' | 'over'

/** Progress of one category against its limit (F3): thin bar and "còn/vượt" words. */
export function categoryLimitStatus(
  limit: Pick<BudgetCategoryLimit, 'limitMinor' | 'spentMinor' | 'remainingMinor'>,
  format: (amountMinor: string) => string,
) {
  const limitMinor = BigInt(limit.limitMinor)
  const spentMinor = BigInt(limit.spentMinor)
  const remainingMinor = BigInt(limit.remainingMinor)
  const over = remainingMinor < 0n
  // Same 80% line as the server's alert (BR-18), so the bar and the push agree.
  const tone: CategoryLimitTone = over
    ? 'over'
    : limitMinor > 0n && spentMinor * 100n >= limitMinor * 80n
      ? 'near'
      : 'within'
  const progress = limitMinor > 0n ? Math.min(1, Number(spentMinor) / Number(limitMinor)) : 1
  const text = over
    ? `Vượt ${format((-remainingMinor).toString())}`
    : `Còn ${format(remainingMinor.toString())}`
  return { tone, progress, text, limit: format(limit.limitMinor) }
}

/**
 * Sum of the category limits when it is larger than the total limit, for the soft warning in
 * Cài đặt › Ngân sách; null otherwise. Category limits stay valid either way (BR-11).
 */
export function categoryLimitsOverTotal(
  budget: Pick<Budget, 'limitMinor' | 'categories'> | null | undefined,
) {
  if (!budget?.limitMinor || !budget.categories?.length) return null
  const sum = budget.categories.reduce((total, item) => total + BigInt(item.limitMinor), 0n)
  return sum > BigInt(budget.limitMinor) ? sum.toString() : null
}

/** `2026-11-27` → `27/11`. */
function shortDate(localDate: string) {
  const [, month, day] = localDate.split('-').map(Number)
  return `${day}/${month}`
}
