import { formatMoney } from '../api/format'

/** What a hidden amount shows, in place of the digits. */
export const HIDDEN_AMOUNT = '•••'
/** What a screen reader says for a hidden amount. */
export const HIDDEN_AMOUNT_LABEL = 'Số tiền đã ẩn'

export type MoneyDisplay = { text: string; accessibilityLabel: string }

export function moneyDisplay(amountMinor: string, currency: string, hidden: boolean): MoneyDisplay {
  if (hidden) return { text: HIDDEN_AMOUNT, accessibilityLabel: HIDDEN_AMOUNT_LABEL }
  const text = formatMoney(amountMinor, currency)
  return { text, accessibilityLabel: text }
}

/** Screen-reader text for a sentence that may hold hidden amounts. */
export function spokenAmounts(text: string) {
  if (text.trim() === HIDDEN_AMOUNT) return HIDDEN_AMOUNT_LABEL
  return text.split(HIDDEN_AMOUNT).join(HIDDEN_AMOUNT_LABEL.toLowerCase())
}

export function parseStoredVisibility(value: string | null | undefined) {
  return value === 'hidden'
}
