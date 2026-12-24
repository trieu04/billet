/** Same output as the app's `formatMoney`, so a push reads like the screen it opens. */
export function formatMinor(amountMinor: bigint, currency: string): string {
  const formatted = new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency,
    maximumFractionDigits: currency === 'VND' ? 0 : 2,
  }).format(Number(amountMinor))
  return currency === 'VND' ? formatted.replace(/\s*₫/, '₫') : formatted
}
