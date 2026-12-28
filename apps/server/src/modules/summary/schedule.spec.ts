import { isoWeekKey, nextSummaryRun, summaryDeduplicationKey, summaryPeriod } from './schedule'

const HCM = { timeZone: 'Asia/Ho_Chi_Minh', startDay: 1 }

describe('nextSummaryRun', () => {
  it('runs on Monday 09:00 local for the week', () => {
    // Thursday 2026-12-17 10:00 in Ho Chi Minh (UTC+7).
    const after = new Date('2026-12-17T03:00:00Z')
    expect(nextSummaryRun('week', HCM, after).toISOString()).toBe('2026-12-21T02:00:00.000Z')
  })

  it('uses the same Monday when 09:00 has not passed yet', () => {
    const after = new Date('2026-12-21T01:59:00Z')
    expect(nextSummaryRun('week', HCM, after).toISOString()).toBe('2026-12-21T02:00:00.000Z')
  })

  it('moves to the next Monday at or after 09:00', () => {
    const after = new Date('2026-12-21T02:00:00Z')
    expect(nextSummaryRun('week', HCM, after).toISOString()).toBe('2026-12-28T02:00:00.000Z')
  })

  it('runs on the first day of the next cycle', () => {
    const rule = { timeZone: 'Asia/Ho_Chi_Minh', startDay: 25 }
    const after = new Date('2026-12-18T00:00:00Z')
    expect(nextSummaryRun('cycle', rule, after).toISOString()).toBe('2026-12-25T02:00:00.000Z')
  })

  it('keeps 09:00 local across a DST change', () => {
    const berlin = { timeZone: 'Europe/Berlin', startDay: 1 }
    // Clocks go forward on Sunday 2027-03-28; the Monday after is UTC+2.
    expect(nextSummaryRun('week', berlin, new Date('2027-03-25T12:00:00Z')).toISOString()).toBe(
      '2027-03-29T07:00:00.000Z',
    )
    // Clocks go back on Sunday 2026-10-25; the Monday after is UTC+1.
    expect(nextSummaryRun('week', berlin, new Date('2026-10-22T12:00:00Z')).toISOString()).toBe(
      '2026-10-26T08:00:00.000Z',
    )
    const newYork = { timeZone: 'America/New_York', startDay: 1 }
    // The cycle starts on 2027-03-14, the day clocks go forward at 02:00.
    const cycle = nextSummaryRun('cycle', { ...newYork, startDay: 14 }, new Date('2027-03-01Z'))
    expect(cycle.toISOString()).toBe('2027-03-14T13:00:00.000Z')
  })
})

describe('summaryPeriod', () => {
  it('covers Monday to Sunday of the previous week', () => {
    expect(summaryPeriod('week', '2026-12-21', 1)).toEqual({
      kind: 'week',
      key: '2026-W51',
      startDate: '2026-12-14',
      endDate: '2026-12-20',
      previousStartDate: '2026-12-07',
      previousEndDate: '2026-12-13',
    })
  })

  it('covers the cycle that closed the day before', () => {
    expect(summaryPeriod('cycle', '2027-01-01', 1)).toMatchObject({
      key: '2026-12',
      startDate: '2026-12-01',
      endDate: '2026-12-31',
      previousStartDate: '2026-11-01',
      previousEndDate: '2026-11-30',
    })
    expect(summaryPeriod('cycle', '2026-12-25', 25)).toMatchObject({
      key: '2026-12',
      startDate: '2026-11-25',
      endDate: '2026-12-24',
      previousStartDate: '2026-10-25',
      previousEndDate: '2026-11-24',
    })
  })

  it('returns null when the run day no longer fits the rule', () => {
    // Planned for the 1st, then the cycle start day changed to 15 mid-cycle.
    expect(summaryPeriod('cycle', '2027-01-01', 15)).toBeNull()
    expect(summaryPeriod('week', '2026-12-22', 1)).toBeNull()
  })

  it('reschedules for the new start day after a mid-cycle change', () => {
    const rule = { timeZone: 'Asia/Ho_Chi_Minh', startDay: 15 }
    const next = nextSummaryRun('cycle', rule, new Date('2026-12-20T00:00:00Z'))
    expect(next.toISOString()).toBe('2027-01-15T02:00:00.000Z')
    expect(summaryPeriod('cycle', '2027-01-15', 15)).toMatchObject({
      startDate: '2026-12-15',
      endDate: '2027-01-14',
    })
  })
})

describe('isoWeekKey', () => {
  it.each([
    ['2026-12-14', '2026-W51'],
    ['2026-12-28', '2026-W53'],
    ['2027-01-04', '2027-W01'],
    ['2024-12-30', '2025-W01'],
    ['2021-01-03', '2020-W53'],
  ])('%s is %s', (date, key) => {
    expect(isoWeekKey(date)).toBe(key)
  })

  it('builds the deduplication key from the design', () => {
    expect(summaryDeduplicationKey({ kind: 'week', key: '2026-W51' })).toBe('summary:week:2026-W51')
    expect(summaryDeduplicationKey({ kind: 'cycle', key: '2026-12' })).toBe('summary:cycle:2026-12')
  })
})
