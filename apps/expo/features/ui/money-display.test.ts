import { describe, expect, it } from 'vitest'

import { HIDDEN_AMOUNT, moneyDisplay, parseStoredVisibility, spokenAmounts } from './money-display'

describe('moneyDisplay', () => {
  it('shows the formatted amount when visible', () => {
    expect(moneyDisplay('1250000', 'VND', false)).toEqual({
      text: '1.250.000₫',
      accessibilityLabel: '1.250.000₫',
    })
  })

  it('shows dots and a spoken label when hidden', () => {
    expect(moneyDisplay('1250000', 'VND', true)).toEqual({
      text: '•••',
      accessibilityLabel: 'Số tiền đã ẩn',
    })
  })
})

describe('spokenAmounts', () => {
  it('reads hidden amounts inside a sentence', () => {
    expect(spokenAmounts(`Còn ${HIDDEN_AMOUNT} cho 9 ngày`)).toBe('Còn số tiền đã ẩn cho 9 ngày')
    expect(spokenAmounts('Còn 1.000₫')).toBe('Còn 1.000₫')
    expect(spokenAmounts(HIDDEN_AMOUNT)).toBe('Số tiền đã ẩn')
  })
})

describe('parseStoredVisibility', () => {
  it('hides only for the stored hidden flag', () => {
    expect(parseStoredVisibility('hidden')).toBe(true)
    expect(parseStoredVisibility('visible')).toBe(false)
    expect(parseStoredVisibility(null)).toBe(false)
  })
})
