import { formatMoney } from '@/lib/money'

export function vnd(amount: number): string {
  return formatMoney(String(amount), 'VND')
}
