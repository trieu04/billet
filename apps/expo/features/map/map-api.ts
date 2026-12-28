import { apiRequest } from '../api/client'
import type { MapPoints } from './map-model'

/** Expenses saved with coordinates in `[from, to)`, newest first, at most 1,000 (BR-21). */
export function fetchMapPoints(
  token: string,
  range: { from: string; to: string },
  currency: string,
) {
  const query = new URLSearchParams({ currency, from: range.from, to: range.to })
  return apiRequest<MapPoints>(`/expenses/map?${query.toString()}`, { token })
}
