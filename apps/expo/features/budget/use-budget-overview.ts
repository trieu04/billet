import { useCallback } from 'react'

import { useApiResource } from '../api/use-api-resource'
import { fetchBudget, fetchSettings } from './budget-api'

/**
 * Budget overview for cycle `month` (defaults to the cycle in progress) in the account's default
 * currency, with the settings it was read with.
 */
export function useBudgetOverview(month?: string) {
  const load = useCallback(
    async (token: string) => {
      const settings = await fetchSettings(token)
      const budget = await fetchBudget(token, settings.defaultCurrency, month)
      return { budget, settings }
    },
    [month],
  )
  return useApiResource(load)
}
