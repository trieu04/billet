import { describe, expect, it } from 'vitest'

import type { Budget } from '../api/types'
import {
  categoryLimitStatus,
  categoryLimitsOverTotal,
  cycleLabel,
  cyclePreview,
  paceStrip,
  paceStripText,
} from './budget-model'

const money = (minor: string) => `${Number(minor).toLocaleString('vi-VN')}₫`

function budget(
  today: Partial<NonNullable<Budget['today']>> | null,
  limitMinor = '3600000',
): Budget {
  return {
    month: '2026-12',
    currency: 'VND',
    isSet: limitMinor !== null,
    limitMinor,
    effectiveFrom: '2026-12',
    spentMinor: '0',
    remainingMinor: null,
    categories: [],
    cycle: {
      key: '2026-12',
      startDay: 1,
      timezone: 'Asia/Ho_Chi_Minh',
      startDate: '2026-12-01',
      endDate: '2026-12-31',
      from: '',
      to: '',
    },
    today:
      today === null
        ? null
        : {
            date: '2026-12-22',
            daysLeft: 10,
            spentMinor: '85000',
            spentBeforeTodayMinor: '2400000',
            allowanceMinor: '120000',
            overMinor: '0',
            state: 'within',
            ...today,
          },
  }
}

describe('cycleLabel', () => {
  it('names the month, with dates when cycles do not start on the 1st', () => {
    const cycle = { key: '2026-12', startDay: 1, startDate: '2026-12-01', endDate: '2026-12-31' }
    expect(cycleLabel(cycle)).toBe('Tháng 12')
    expect(
      cycleLabel({ key: '2026-12', startDay: 27, startDate: '2026-11-27', endDate: '2026-12-26' }),
    ).toBe('Tháng 12 · 27/11 – 26/12')
  })
})

describe('cyclePreview', () => {
  it('previews the cycle a start day gives today', () => {
    const today = new Date(2026, 11, 18)
    expect(cyclePreview(27, today)).toBe('Tháng 12: 27/11 – 26/12')
    expect(cyclePreview(1, today)).toBe('Tháng 12: 1/12 – 31/12')
    expect(cyclePreview(10, today)).toBe('Tháng 12: 10/12 – 9/1')
    expect(cyclePreview(18, today)).toBe('Tháng 1: 18/12 – 17/1')
  })
})

describe('paceStrip', () => {
  it('hides without a limit or outside the cycle in progress', () => {
    expect(paceStrip(null)).toBeNull()
    expect(paceStrip(budget({ allowanceMinor: null, state: null }, ''))).toBeNull()
    expect(paceStrip(budget(null))).toBeNull()
  })

  it('reads the four states', () => {
    const within = paceStrip(budget({}))
    expect(within).toMatchObject({ tone: 'within', daysLeft: 10 })
    expect(within?.progress).toBeCloseTo(85000 / 120000)
    expect(paceStripText(within!, money)).toMatchObject({
      title: 'Hôm nay 85.000₫',
      detail: 'Mức 120.000₫/ngày · còn 10 ngày',
    })
    expect(paceStrip(budget({ spentMinor: '110000', state: 'near' }))?.tone).toBe('near')
    const over = paceStrip(budget({ spentMinor: '135000', overMinor: '15000', state: 'over' }))
    expect(over).toMatchObject({ tone: 'over', progress: 1 })
    expect(paceStripText(over!, money).detail).toBe('Vượt 15.000₫ · mức 120.000₫/ngày')
    const spentAll = paceStrip(
      budget({ spentBeforeTodayMinor: '3700000', allowanceMinor: '0', state: 'over' }),
    )
    expect(spentAll?.tone).toBe('overBudget')
    expect(paceStripText(spentAll!, money)).toMatchObject({
      title: 'Đã vượt ngân sách tháng 12',
      detail: 'Hôm nay 85.000₫ · còn 10 ngày',
    })
  })

  it('reads a full sentence for screen readers', () => {
    const strip = paceStrip(budget({ state: 'near', spentMinor: '110000' }))!
    expect(paceStripText(strip, money).spoken).toBe(
      'Hôm nay đã chi 110.000₫, gần chạm mức 120.000₫ mỗi ngày, còn 10 ngày.',
    )
  })
})

describe('categoryLimitStatus', () => {
  it('says what is left while within the limit', () => {
    expect(
      categoryLimitStatus(
        { limitMinor: '1000000', spentMinor: '300000', remainingMinor: '700000' },
        money,
      ),
    ).toEqual({ tone: 'within', progress: 0.3, text: 'Còn 700.000₫', limit: '1.000.000₫' })
  })

  it('turns near at the 80% alert line', () => {
    const status = categoryLimitStatus(
      { limitMinor: '1000000', spentMinor: '800000', remainingMinor: '200000' },
      money,
    )
    expect(status.tone).toBe('near')
    expect(status.text).toBe('Còn 200.000₫')
  })

  it('says how far over and caps the bar', () => {
    expect(
      categoryLimitStatus(
        { limitMinor: '500000', spentMinor: '650000', remainingMinor: '-150000' },
        money,
      ),
    ).toMatchObject({ tone: 'over', progress: 1, text: 'Vượt 150.000₫' })
  })
})

describe('categoryLimitsOverTotal', () => {
  const limit = (categoryId: string, limitMinor: string) => ({
    categoryId,
    limitMinor,
    effectiveFrom: '2026-12',
    spentMinor: '0',
    remainingMinor: limitMinor,
  })

  it('returns the sum when category limits add up to more than the total', () => {
    expect(
      categoryLimitsOverTotal({
        limitMinor: '3000000',
        categories: [limit('1', '2000000'), limit('2', '1500000')],
      }),
    ).toBe('3500000')
  })

  it('stays quiet when within the total or there is no total', () => {
    expect(
      categoryLimitsOverTotal({ limitMinor: '3000000', categories: [limit('1', '3000000')] }),
    ).toBeNull()
    expect(categoryLimitsOverTotal({ limitMinor: null, categories: [limit('1', '1')] })).toBeNull()
  })
})
