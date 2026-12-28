import { normalizeText } from '../../shared/text/normalize'

export const SEARCH_KEY_MAX_LENGTH = 900
const MAX_SEARCH_TERMS = 8

type SearchableFields = {
  caption: string | null
  merchant: string | null
  location: string | null
}

/**
 * Normalized caption, merchant and location for accent- and case-insensitive search. Matches
 * the backfill in the `AddExpenseSearchKey` migration.
 */
export function expenseSearchKey(fields: SearchableFields): string | null {
  const key = [fields.caption, fields.merchant, fields.location]
    .map((value) => (value ? normalizeText(value) : ''))
    .filter(Boolean)
    .join(' ')
    .slice(0, SEARCH_KEY_MAX_LENGTH)
    .trim()
  return key || null
}

/** Distinct normalized words of a query; every word must appear in the search key. */
export function searchTerms(query: string | undefined): string[] {
  if (!query) return []
  return [...new Set(normalizeText(query).split(' ').filter(Boolean))].slice(0, MAX_SEARCH_TERMS)
}

/**
 * The place an expense groups under: its learning `merchantKey`, else its normalized merchant
 * name. Manually typed merchants have no `merchantKey`.
 */
export function placeKeyOf(merchantKey: string | null, merchant: string | null): string | null {
  if (merchantKey) return merchantKey
  return merchant ? normalizeText(merchant) || null : null
}
