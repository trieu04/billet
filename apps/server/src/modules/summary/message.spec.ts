import { summaryMessage, type SummaryMessageInput } from './message'

const base: SummaryMessageInput = {
  kind: 'week',
  startDate: '2026-12-14',
  endDate: '2026-12-20',
  totalMinor: 1_250_000n,
  count: 14,
  currency: 'VND',
  topCategory: 'Ăn uống',
  changePercent: -12.4,
  hideAmounts: false,
}

describe('summaryMessage', () => {
  it('writes total, count, top category and change', () => {
    expect(summaryMessage(base)).toEqual({
      title: 'Tuần 14/12 – 20/12',
      body: 'Đã chi 1.250.000₫ · 14 khoảnh khắc · nhiều nhất cho Ăn uống · ít hơn tuần trước 12%',
    })
  })

  it('leaves the percent out when the previous period was zero (FR-12)', () => {
    const { body } = summaryMessage({ ...base, changePercent: null })
    expect(body).toBe('Đã chi 1.250.000₫ · 14 khoảnh khắc · nhiều nhất cho Ăn uống')
  })

  it('leaves amounts out when hidden', () => {
    const { title, body } = summaryMessage({ ...base, hideAmounts: true, changePercent: 30 })
    expect(body).toBe('14 khoảnh khắc đã ghi · nhiều nhất cho Ăn uống · nhiều hơn tuần trước 30%')
    expect(`${title} ${body}`).not.toMatch(/\d[\d.]*₫/)
  })

  it('names the cycle and its change', () => {
    const message = summaryMessage({
      ...base,
      kind: 'cycle',
      startDate: '2026-11-25',
      endDate: '2026-12-24',
      changePercent: 0.2,
    })
    expect(message.title).toBe('Kỳ 25/11 – 24/12')
    expect(message.body).toContain('gần bằng kỳ trước')
    expect(summaryMessage({ ...base, changePercent: 0 }).body).toContain('bằng tuần trước')
  })
})
