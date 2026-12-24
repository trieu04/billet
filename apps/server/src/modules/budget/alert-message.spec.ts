import {
  alertDeduplicationKey,
  budgetAlertMessage,
  formatMinor,
  reachedThreshold,
} from './alert-message'

describe('reachedThreshold', () => {
  it.each([
    ['0', null],
    ['799999', null],
    ['800000', 80],
    ['999999', 80],
    ['1000000', 100],
    ['1500000', 100],
  ] as const)('spending %s of 1.000.000 reaches %s', (spent, expected) => {
    expect(reachedThreshold(BigInt(spent), 1000000n)).toBe(expected)
  })

  it('never alerts without a positive limit', () => {
    expect(reachedThreshold(100n, 0n)).toBeNull()
  })
})

describe('alertDeduplicationKey', () => {
  it('follows BR-18', () => {
    expect(alertDeduplicationKey('total', '2026-12', 80)).toBe('budget:total:2026-12:80')
    expect(alertDeduplicationKey('category:3', '2026-12', 100)).toBe(
      'budget:category:3:2026-12:100',
    )
  })
})

describe('budgetAlertMessage', () => {
  const base = {
    cycleKey: '2026-12',
    categoryName: null,
    limitMinor: 5000000n,
    daysLeft: 9,
    currency: 'VND',
    hideAmounts: false,
  }

  it('writes the 80% total alert from the design', () => {
    expect(budgetAlertMessage({ ...base, threshold: 80, spentMinor: 4000000n })).toEqual({
      title: 'Ngân sách tháng 12',
      body: 'Đã dùng 80% ngân sách tháng 12 · còn 1.000.000₫ cho 9 ngày',
    })
  })

  it('says "hôm nay" on the last day of the cycle', () => {
    expect(
      budgetAlertMessage({ ...base, threshold: 80, spentMinor: 4500000n, daysLeft: 1 }).body,
    ).toBe('Đã dùng 80% ngân sách tháng 12 · còn 500.000₫ cho hôm nay')
  })

  it('names the category and the amount over its limit', () => {
    expect(
      budgetAlertMessage({
        ...base,
        threshold: 100,
        categoryName: 'Mua sắm',
        limitMinor: 1000000n,
        spentMinor: 1040000n,
      }),
    ).toEqual({
      title: 'Hạn mức Mua sắm',
      body: 'Đã vượt hạn mức Mua sắm tháng 12 · vượt 40.000₫',
    })
  })

  it('says the budget is used up when spending equals the limit', () => {
    expect(budgetAlertMessage({ ...base, threshold: 100, spentMinor: 5000000n }).body).toBe(
      'Bạn đã dùng hết ngân sách tháng 12',
    )
  })

  it('leaves amounts out when they are hidden', () => {
    expect(
      budgetAlertMessage({ ...base, threshold: 80, spentMinor: 4000000n, hideAmounts: true }).body,
    ).toBe('Bạn đã dùng 80% ngân sách tháng 12')
    expect(
      budgetAlertMessage({ ...base, threshold: 100, spentMinor: 6000000n, hideAmounts: true }).body,
    ).toBe('Bạn đã dùng hết ngân sách tháng 12')
  })
})

describe('formatMinor', () => {
  it('matches the app format', () => {
    expect(formatMinor(1000000n, 'VND')).toBe('1.000.000₫')
  })
})
