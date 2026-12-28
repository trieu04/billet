import { describe, expect, it } from 'vitest'

import type { Expense } from '@/features/api/types'

import {
  activeFilterCount,
  amountInput,
  dayLabel,
  emptyFilters,
  expenseQuery,
  filtersFromParams,
  filtersToParams,
  formatCompactMoney,
  groupByDay,
  monthGrid,
  periodRange,
  resultButton,
  type SearchFilters,
} from './search-model'

// 15/12/2026 10:00 local time.
const NOW = new Date(2026, 11, 15, 10, 0)

const filters = (patch: Partial<SearchFilters>): SearchFilters => ({ ...emptyFilters, ...patch })

function expense(id: string, occurredAt: Date, amountMinor: string): Expense {
  return {
    id,
    amountMinor,
    currency: 'VND',
    occurredAt: occurredAt.toISOString(),
    occurredTimezone: 'Asia/Ho_Chi_Minh',
    categoryId: '1',
    mediaAssetId: null,
    caption: null,
    merchant: null,
    location: null,
    version: 1,
    createdAt: occurredAt.toISOString(),
    updatedAt: occurredAt.toISOString(),
  }
}

describe('filters and the screen URL', () => {
  it('round-trips every filter', () => {
    const value = filters({
      q: 'phở',
      period: 'custom',
      from: '2026-12-01',
      to: '2026-12-10',
      categoryIds: ['1', '4'],
      merchantKey: 'pho thin',
      merchantName: 'Phở Thìn',
      minAmount: '10000',
      maxAmount: '500000',
      media: 'with',
    })
    expect(filtersFromParams(filtersToParams(value))).toEqual(value)
  })

  it('leaves empty filters out of the URL', () => {
    expect(Object.values(filtersToParams(emptyFilters)).filter(Boolean)).toEqual([])
  })

  it('drops malformed params', () => {
    expect(
      filtersFromParams({
        period: 'custom',
        from: '2026-13-01',
        to: '2026-12-10',
        category: '1,abc,0',
        min: '-5',
        media: 'sometimes',
        merchantName: 'Phở Thìn',
      }),
    ).toEqual(filters({ categoryIds: ['1'] }))
  })
})

describe('periodRange', () => {
  it('covers whole local days for each chip', () => {
    expect(periodRange(filters({ period: 'this-month' }), NOW)).toEqual({
      from: new Date(2026, 11, 1),
      to: new Date(2027, 0, 1),
    })
    expect(periodRange(filters({ period: 'last-month' }), NOW)).toEqual({
      from: new Date(2026, 10, 1),
      to: new Date(2026, 11, 1),
    })
    expect(periodRange(filters({ period: '30-days' }), NOW)).toEqual({
      from: new Date(2026, 10, 16),
      to: new Date(2026, 11, 16),
    })
  })

  it('includes both picked days, in either order', () => {
    expect(
      periodRange(filters({ period: 'custom', from: '2026-12-10', to: '2026-12-01' }), NOW),
    ).toEqual({ from: new Date(2026, 11, 1), to: new Date(2026, 11, 11) })
  })

  it('means all time without a period', () => {
    expect(periodRange(emptyFilters, NOW)).toBeNull()
  })
})

describe('expenseQuery', () => {
  it('maps filters to the API parameters', () => {
    const query = expenseQuery(
      filters({
        q: '  phở  ',
        period: 'this-month',
        categoryIds: ['1', '4'],
        merchantKey: 'pho thin',
        minAmount: '10000',
        media: 'without',
      }),
      NOW,
      { limit: 0 },
    )
    expect(Object.fromEntries(query)).toMatchObject({
      limit: '0',
      q: 'phở',
      from: new Date(2026, 11, 1).toISOString(),
      to: new Date(2027, 0, 1).toISOString(),
      merchantKey: 'pho thin',
      minAmountMinor: '10000',
      hasMedia: 'false',
    })
    expect(query.getAll('categoryId')).toEqual(['1', '4'])
    expect(query.has('maxAmountMinor')).toBe(false)
  })

  it('passes the cursor of the next page', () => {
    expect(expenseQuery(emptyFilters, NOW, { limit: 30, cursor: 'abc' }).get('cursor')).toBe('abc')
  })
})

describe('activeFilterCount', () => {
  it('counts filter groups from the sheet only', () => {
    expect(activeFilterCount(filters({ q: 'pho', period: 'this-month' }))).toBe(0)
    expect(
      activeFilterCount(
        filters({ categoryIds: ['1', '2'], minAmount: '1', maxAmount: '2', media: 'with' }),
      ),
    ).toBe(3)
  })
})

describe('resultButton', () => {
  it('leaves the total out when amounts are hidden', () => {
    expect(resultButton([{ currency: 'VND', totalMinor: '1200000', count: 12 }], true)).toEqual({
      label: 'Xem 12 khoản',
      disabled: false,
    })
  })

  it('counts the results and their total', () => {
    expect(resultButton([{ currency: 'VND', totalMinor: '1200000', count: 12 }])).toEqual({
      label: 'Xem 12 khoản · 1,2tr',
      disabled: false,
    })
  })

  it('is locked when nothing matches', () => {
    expect(resultButton([])).toEqual({ label: 'Không có khoản nào', disabled: true })
  })

  it('waits while counting', () => {
    expect(resultButton(null).disabled).toBe(true)
  })
})

describe('formatCompactMoney', () => {
  it('shortens VND', () => {
    expect(formatCompactMoney('680000', 'VND')).toBe('680k')
    expect(formatCompactMoney('5000000', 'VND')).toBe('5tr')
    expect(formatCompactMoney('900', 'VND')).toBe('900₫')
  })
})

describe('groupByDay', () => {
  it('groups by local day with day totals', () => {
    const groups = groupByDay(
      [
        expense('3', new Date(2026, 11, 15, 9), '30000'),
        expense('2', new Date(2026, 11, 15, 7), '20000'),
        expense('1', new Date(2026, 11, 13, 23, 30), '10000'),
      ],
      NOW,
    )
    expect(groups.map(({ date, label, totals }) => ({ date, label, totals }))).toEqual([
      { date: '2026-12-15', label: 'Hôm nay', totals: [{ currency: 'VND', totalMinor: '50000' }] },
      {
        date: '2026-12-13',
        label: 'CN, 13/12',
        totals: [{ currency: 'VND', totalMinor: '10000' }],
      },
    ])
    expect(groups[0].expenses.map((row) => row.id)).toEqual(['3', '2'])
  })

  it('labels yesterday and other years', () => {
    expect(dayLabel('2026-12-14', NOW)).toBe('Hôm qua')
    expect(dayLabel('2025-12-15', NOW)).toBe('T2, 15/12/2025')
  })
})

describe('amountInput', () => {
  it('keeps digits only', () => {
    expect(amountInput('1.200.000₫')).toBe('1200000')
    expect(amountInput('00')).toBe('0')
    expect(amountInput('')).toBeNull()
  })
})

describe('monthGrid', () => {
  it('starts on Monday', () => {
    const grid = monthGrid(2026, 11)
    expect(grid.slice(0, 2)).toEqual([null, '2026-12-01'])
    expect(grid.at(-1)).toBe('2026-12-31')
  })
})
