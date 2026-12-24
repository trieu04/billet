import { formatMinor } from '../../shared/money/format'
import type { SummaryKind } from './schedule'

export type SummaryMessageInput = {
  kind: SummaryKind
  startDate: string
  endDate: string
  totalMinor: bigint
  count: number
  currency: string
  topCategory: string | null
  /** Percent change from the previous period; null when the previous period was zero (FR-12). */
  changePercent: number | null
  hideAmounts: boolean
}

export function summaryMessage(input: SummaryMessageInput): { title: string; body: string } {
  const title =
    input.kind === 'week'
      ? `Tuần ${shortDate(input.startDate)} – ${shortDate(input.endDate)}`
      : `Kỳ ${shortDate(input.startDate)} – ${shortDate(input.endDate)}`
  const moments = `${input.count} khoảnh khắc`
  const parts = [
    input.hideAmounts
      ? `${moments} đã ghi`
      : `Đã chi ${formatMinor(input.totalMinor, input.currency)} · ${moments}`,
  ]
  if (input.topCategory) parts.push(`nhiều nhất cho ${input.topCategory}`)
  const change = changePhrase(input.changePercent, input.kind === 'week' ? 'tuần' : 'kỳ')
  if (change) parts.push(change)
  return { title, body: parts.join(' · ') }
}

function changePhrase(percent: number | null, unit: string) {
  if (percent === null) return null
  const rounded = Math.round(Math.abs(percent))
  if (percent === 0) return `bằng ${unit} trước`
  if (rounded === 0) return `gần bằng ${unit} trước`
  return `${percent > 0 ? 'nhiều' : 'ít'} hơn ${unit} trước ${rounded}%`
}

/** `2026-12-07` → `7/12`, as the app writes short dates. */
function shortDate(localDate: string) {
  const [, month, day] = localDate.split('-').map(Number)
  return `${day}/${month}`
}
