import { formatMinor } from '../../shared/money/format'

export { formatMinor }
export type AlertThreshold = 80 | 100

/** Highest fixed threshold (BR-18) the spending has reached, if any. */
export function reachedThreshold(spentMinor: bigint, limitMinor: bigint): AlertThreshold | null {
  if (limitMinor <= 0n) return null
  if (spentMinor * 100n >= limitMinor * 100n) return 100
  if (spentMinor * 100n >= limitMinor * 80n) return 80
  return null
}

/** `budget:{total|category:<id>}:{YYYY-MM}:{80|100}`, sent at most once per cycle. */
export function alertDeduplicationKey(scope: string, cycleKey: string, threshold: AlertThreshold) {
  return `budget:${scope}:${cycleKey}:${threshold}`
}

export type BudgetAlertMessageInput = {
  threshold: AlertThreshold
  cycleKey: string
  /** Null for the total budget. */
  categoryName: string | null
  limitMinor: bigint
  spentMinor: bigint
  /** Days left in the cycle, including today. */
  daysLeft: number
  currency: string
  hideAmounts: boolean
}

export function budgetAlertMessage(input: BudgetAlertMessageInput): {
  title: string
  body: string
} {
  const month = `tháng ${Number(input.cycleKey.slice(5, 7))}`
  const target = input.categoryName
    ? `hạn mức ${input.categoryName} ${month}`
    : `ngân sách ${month}`
  const title = input.categoryName ? `Hạn mức ${input.categoryName}` : `Ngân sách ${month}`
  const over = input.spentMinor - input.limitMinor

  if (input.threshold === 80) {
    if (input.hideAmounts) return { title, body: `Bạn đã dùng 80% ${target}` }
    const days = input.daysLeft <= 1 ? 'hôm nay' : `${input.daysLeft} ngày`
    const remaining = formatMinor(input.limitMinor - input.spentMinor, input.currency)
    return { title, body: `Đã dùng 80% ${target} · còn ${remaining} cho ${days}` }
  }

  if (input.hideAmounts || over === 0n) return { title, body: `Bạn đã dùng hết ${target}` }
  return { title, body: `Đã vượt ${target} · vượt ${formatMinor(over, input.currency)}` }
}
