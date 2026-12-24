import { apiRequest } from '../api/client'
import type { Budget, Settings } from '../api/types'

export async function fetchBudget(token: string, currency: string, month?: string) {
  const query = new URLSearchParams({ currency })
  if (month) query.set('month', month)
  return apiRequest<Budget>(`/budgets?${query.toString()}`, { token })
}

/** Sets the total limit from cycle `month` onwards (BR-10). */
export function setBudgetLimit(token: string, month: string, currency: string, limitMinor: string) {
  return apiRequest<Budget>('/budgets', {
    body: { currency, limitMinor, month },
    method: 'PUT',
    token,
  })
}

/** "Bỏ hạn mức": no total limit from cycle `month` onwards; earlier cycles keep theirs. */
export function clearBudgetLimit(token: string, month: string, currency: string) {
  const query = new URLSearchParams({ currency, month })
  return apiRequest<Budget>(`/budgets?${query.toString()}`, { method: 'DELETE', token })
}

export function fetchSettings(token: string) {
  return apiRequest<Settings>('/profile/settings', { token })
}

/** Day of the month (1–28) budget cycles start on; takes effect from the cycle in progress. */
export function setCycleStartDay(token: string, budgetCycleStartDay: number) {
  return apiRequest<Settings>('/profile/settings', {
    body: { budgetCycleStartDay },
    method: 'PATCH',
    token,
  })
}

/** Sets a recurring category limit from cycle `month` onwards (F3). */
export function setCategoryLimit(
  token: string,
  categoryId: string,
  month: string,
  currency: string,
  limitMinor: string,
) {
  return apiRequest<Budget>(`/budgets/categories/${encodeURIComponent(categoryId)}`, {
    body: { currency, limitMinor, month },
    method: 'PUT',
    token,
  })
}

/** Removes a category limit from cycle `month` onwards; earlier cycles keep theirs. */
export function clearCategoryLimit(
  token: string,
  categoryId: string,
  month: string,
  currency: string,
) {
  const query = new URLSearchParams({ currency, month })
  return apiRequest<Budget>(
    `/budgets/categories/${encodeURIComponent(categoryId)}?${query.toString()}`,
    { method: 'DELETE', token },
  )
}
