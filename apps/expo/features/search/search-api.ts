import { apiRequest } from '@/features/api/client'
import type { ExpenseList, Profile } from '@/features/api/types'

import { expenseQuery, type SearchFilters } from './search-model'

/** A place from `GET /expenses/places`. */
export type SpendingPlace = {
  merchantKey: string
  merchant: string
  count: number
  totalMinor: string
  lastOccurredAt: string
}

export const RESULT_PAGE_SIZE = 30

export function searchExpenses(
  token: string,
  filters: SearchFilters,
  now: Date,
  cursor?: string | null,
) {
  const query = expenseQuery(filters, now, { limit: RESULT_PAGE_SIZE, cursor })
  return apiRequest<ExpenseList>(`/expenses?${query.toString()}`, { token })
}

/** Totals only (`limit=0`), for the live count on the filter sheet. */
export function countExpenses(token: string, filters: SearchFilters, now: Date) {
  const query = expenseQuery(filters, now, { limit: 0 })
  return apiRequest<ExpenseList>(`/expenses?${query.toString()}`, { token }).then(
    (list) => list.totals,
  )
}

export function frequentPlaces(token: string, currency: string, q: string) {
  const query = new URLSearchParams({ currency, limit: '30' })
  if (q.trim()) query.set('q', q.trim().slice(0, 100))
  return apiRequest<SpendingPlace[]>(`/expenses/places?${query.toString()}`, { token })
}

export function defaultCurrency(token: string) {
  return apiRequest<Profile>('/profile', { token }).then(
    (profile) => profile.settings.defaultCurrency,
  )
}
