import { describe, expect, it } from 'vitest'

import type { SpendingReport } from '../../api/types'
import {
  budgetMonthLabel,
  budgetPace,
  budgetStatus,
  chartBuckets,
  comparisonSummary,
  compactMoney,
  defaultBucketKey,
  elapsedDays,
  formatInsightDay,
  periodTitle,
  reportQuery,
  reportWindow,
  linkedPeriod,
  offsetForDate,
  weekDailyLimit,
} from './statistics-model'

// Friday 27 November 2026, mid-afternoon.
const today = new Date(2026, 10, 27, 14, 30)

function report(overrides: Partial<SpendingReport> = {}): SpendingReport {
  return {
    categories: [],
    comparison: {
      changePercent: 12.4,
      count: 3,
      from: new Date(2026, 10, 17).toISOString(),
      to: new Date(2026, 10, 24).toISOString(),
      totalMinor: '100000',
    },
    count: 4,
    currency: 'VND',
    insights: [],
    series: [],
    totalMinor: '112400',
    ...overrides,
  }
}

describe('reportWindow', () => {
  it('starts the week on Monday and ends the current query tonight', () => {
    const range = reportWindow('week', 0, today)

    expect(range.start).toEqual(new Date(2026, 10, 23))
    expect(range.end).toEqual(new Date(2026, 10, 30))
    expect(range.to).toEqual(new Date(2026, 10, 28))
    expect(range.isCurrent).toBe(true)
    expect(range.granularity).toBe('day')
  })

  it('treats Sunday as the last day of its week', () => {
    const range = reportWindow('week', 0, new Date(2026, 10, 29, 9))

    expect(range.start).toEqual(new Date(2026, 10, 23))
  })

  it('queries a whole closed period', () => {
    const range = reportWindow('month', -1, today)

    expect(range.start).toEqual(new Date(2026, 9, 1))
    expect(range.to).toEqual(new Date(2026, 10, 1))
    expect(range.isCurrent).toBe(false)
  })

  it('crosses year boundaries and never moves into the future', () => {
    expect(reportWindow('month', -11, today).start).toEqual(new Date(2025, 11, 1))
    expect(reportWindow('week', 3, today).offset).toBe(0)
  })

  it('reports a year by month', () => {
    const range = reportWindow('year', -1, today)

    expect(range.start).toEqual(new Date(2025, 0, 1))
    expect(range.end).toEqual(new Date(2026, 0, 1))
    expect(range.granularity).toBe('month')
  })

  it('builds the report query from the window', () => {
    const query = new URLSearchParams(
      reportQuery(reportWindow('year', 0, today), 'Asia/Ho_Chi_Minh'),
    )

    expect(query.get('from')).toBe(new Date(2026, 0, 1).toISOString())
    expect(query.get('to')).toBe(new Date(2026, 10, 28).toISOString())
    expect(query.get('granularity')).toBe('month')
    expect(query.get('currency')).toBe('VND')
    expect(query.get('compareFrom')).toBe(new Date(2025, 0, 1).toISOString())
    expect(query.get('compareTo')).toBe(new Date(2025, 10, 28).toISOString())
  })
})

describe('comparison range', () => {
  it('compares the elapsed days of this week with the same days of last week', () => {
    const range = reportWindow('week', 0, today)

    expect(range.compareFrom).toEqual(new Date(2026, 10, 16))
    expect(range.compareTo).toEqual(new Date(2026, 10, 21))
  })

  it('compares a month so far with the same number of days of the previous month', () => {
    const range = reportWindow('month', 0, new Date(2026, 2, 31, 10))

    expect(range.compareFrom).toEqual(new Date(2026, 1, 1))
    // February is shorter, so the comparison stops at its end.
    expect(range.compareTo).toEqual(new Date(2026, 2, 1))
  })

  it('compares a closed period with the whole previous one', () => {
    const range = reportWindow('month', -1, today)

    expect(range.compareFrom).toEqual(new Date(2026, 8, 1))
    expect(range.compareTo).toEqual(new Date(2026, 9, 1))
  })
})

describe('month periods on a budget cycle', () => {
  it('runs a cycle from its start day and names it after the month holding most days', () => {
    const range = reportWindow('month', 0, today, 27)

    expect(range.start).toEqual(new Date(2026, 10, 27))
    expect(range.end).toEqual(new Date(2026, 11, 27))
    expect(range.cycleKey).toBe('2026-12')
    expect(range.compareFrom).toEqual(new Date(2026, 9, 27))
    expect(range.compareTo).toEqual(new Date(2026, 9, 28))
  })

  it('puts days before the start day in the cycle that began last month', () => {
    const range = reportWindow('month', 0, new Date(2026, 10, 26, 9), 27)

    expect(range.start).toEqual(new Date(2026, 9, 27))
    expect(range.cycleKey).toBe('2026-11')
  })

  it('names an early start day after its own month', () => {
    expect(reportWindow('month', -1, today, 10).cycleKey).toBe('2026-10')
  })

  it('falls back to calendar months for an invalid start day', () => {
    const range = reportWindow('month', 0, today, 31)

    expect(range.start).toEqual(new Date(2026, 10, 1))
    expect(range.cycleStartDay).toBe(1)
  })

  it('titles a cycle by its key and shows its dates', () => {
    expect(periodTitle(reportWindow('month', 0, today, 27), today)).toEqual({
      caption: 'Tháng này · 27/11 – 26/12',
      title: 'Tháng 12, 2026',
    })
  })
})

describe('budgetPace', () => {
  const cycle = {
    endDate: '2026-12-26',
    from: '2026-11-26T17:00:00.000Z',
    key: '2026-12',
    startDate: '2026-11-27',
    startDay: 27,
    timezone: 'Asia/Ho_Chi_Minh',
    to: '2026-12-26T17:00:00.000Z',
  }
  const day = {
    allowanceMinor: null,
    date: '2026-12-15',
    daysLeft: 12,
    overMinor: null,
    spentBeforeTodayMinor: '0',
    spentMinor: '0',
    state: null,
  }

  it('measures pace on the server cycle, not the calendar month', () => {
    expect(budgetPace({ cycle, today: day })).toEqual({ daysLeft: 12, elapsedShare: 19 / 30 })
  })

  it('has no pace for a closed cycle', () => {
    expect(budgetPace({ cycle, today: null })).toEqual({ daysLeft: 0, elapsedShare: null })
  })

  it('labels a cycle by its key', () => {
    expect(budgetMonthLabel('2026-12')).toBe('tháng 12')
  })
})

describe('chartBuckets', () => {
  it('places series points by date, not by index', () => {
    const buckets = chartBuckets(
      reportWindow('week', 0, today),
      [{ bucket: '2026-11-25', count: 2, totalMinor: '45000' }],
      today,
    )

    expect(buckets.map((bucket) => bucket.axisLabel)).toEqual([
      'T2',
      'T3',
      'T4',
      'T5',
      'T6',
      'T7',
      'CN',
    ])
    expect(buckets[2]).toMatchObject({ amount: 45000, count: 2, label: 'Thứ Tư, 25/11' })
    expect(buckets[4].isCurrent).toBe(true)
    expect(buckets.slice(5).every((bucket) => bucket.isFuture)).toBe(true)
  })

  it('has one bucket per day of the month with sparse axis labels', () => {
    const buckets = chartBuckets(reportWindow('month', -9, today), [], today)

    expect(buckets).toHaveLength(28)
    expect(buckets.filter((bucket) => bucket.axisLabel).map((bucket) => bucket.axisLabel)).toEqual([
      '1',
      '8',
      '15',
      '22',
    ])
  })

  it('has twelve month buckets for a year', () => {
    const buckets = chartBuckets(
      reportWindow('year', 0, today),
      [{ bucket: '2026-03', count: 5, totalMinor: '900000' }],
      today,
    )

    expect(buckets).toHaveLength(12)
    expect(buckets[2]).toMatchObject({ amount: 900000, axisLabel: 'T3', label: 'Tháng 3, 2026' })
    expect(buckets[10].isCurrent).toBe(true)
    expect(buckets[11].isFuture).toBe(true)
  })
})

describe('defaultBucketKey', () => {
  it('prefers today, then the busiest bucket', () => {
    const current = chartBuckets(reportWindow('week', 0, today), [], today)
    const past = chartBuckets(
      reportWindow('week', -1, today),
      [
        { bucket: '2026-11-17', count: 1, totalMinor: '10000' },
        { bucket: '2026-11-19', count: 1, totalMinor: '90000' },
      ],
      today,
    )

    expect(defaultBucketKey(current)).toBe('2026-11-27')
    expect(defaultBucketKey(past)).toBe('2026-11-19')
  })
})

describe('periodTitle', () => {
  it('names weeks by their dates and relative position', () => {
    expect(periodTitle(reportWindow('week', 0, today), today)).toEqual({
      caption: 'Tuần này',
      title: '23 – 29 thg 11',
    })
    expect(periodTitle(reportWindow('week', -4, today), today)).toEqual({
      caption: '4 tuần trước',
      title: '26 thg 10 – 1 thg 11',
    })
  })

  it('adds the year to weeks outside the current year', () => {
    expect(periodTitle(reportWindow('week', -47, today), today).title).toBe(
      '29 thg 12, 2025 – 4 thg 1',
    )
    expect(periodTitle(reportWindow('week', -48, today), today).title).toBe('22 – 28 thg 12, 2025')
  })

  it('names months and years', () => {
    expect(periodTitle(reportWindow('month', -1, today), today)).toEqual({
      caption: 'Tháng trước',
      title: 'Tháng 10, 2026',
    })
    expect(periodTitle(reportWindow('year', -1, today), today)).toEqual({
      caption: 'Năm ngoái',
      title: 'Năm 2025',
    })
  })
})

describe('comparisonSummary', () => {
  it('rounds the change and states the comparison span', () => {
    expect(comparisonSummary(report())).toEqual({
      detail: 'so với 17/11 – 23/11',
      text: '↑ 12%',
      tone: 'up',
    })
  })

  it('never shows a percentage without a previous total', () => {
    const summary = comparisonSummary(
      report({ comparison: { ...report().comparison, changePercent: null, totalMinor: '0' } }),
    )

    expect(summary).toMatchObject({ text: 'Kỳ trước chưa có chi tiêu', tone: 'none' })
  })

  it('calls tiny changes even', () => {
    const summary = comparisonSummary(
      report({ comparison: { ...report().comparison, changePercent: -0.3 } }),
    )

    expect(summary.tone).toBe('flat')
  })
})

describe('formatting helpers', () => {
  it('shortens amounts for chart annotations', () => {
    expect(compactMoney(850)).toBe('850₫')
    expect(compactMoney(85_400)).toBe('85k')
    expect(compactMoney(999_600)).toBe('1tr')
    expect(compactMoney(1_250_000)).toBe('1,3tr')
    expect(compactMoney(2_000_000_000)).toBe('2tỷ')
  })

  it('counts elapsed days including today', () => {
    expect(elapsedDays(reportWindow('week', 0, today))).toBe(5)
    expect(elapsedDays(reportWindow('month', -1, today))).toBe(31)
  })

  it('formats insight dates without timezone drift', () => {
    expect(formatInsightDay('2026-11-01')).toBe('Chủ nhật, 1/11')
  })

  it('compares budget spending against the month pace', () => {
    expect(budgetStatus('500000', '1000000', 0.4).tone).toBe('ahead')
    expect(budgetStatus('400000', '1000000', 0.4).tone).toBe('on')
    expect(budgetStatus('1200000', '1000000', null)).toEqual({ ratio: 1.2, tone: 'over' })
  })
})

describe('linkedPeriod', () => {
  it('reads the period and a valid day', () => {
    expect(linkedPeriod({ period: 'week', date: '2026-12-14' })).toEqual({
      period: 'week',
      date: '2026-12-14',
    })
    expect(linkedPeriod({ period: 'month' })).toEqual({ period: 'month', date: null })
    expect(linkedPeriod({ period: 'month', date: '2026-02-31' })).toEqual({
      period: 'month',
      date: null,
    })
    expect(linkedPeriod({ period: 'year', date: '2026-12-14' })).toBeNull()
    expect(linkedPeriod({})).toBeNull()
  })
})

describe('offsetForDate', () => {
  // Monday 21/12/2026, 09:00 local: the morning a weekly summary arrives.
  const monday = new Date(2026, 11, 21, 9, 0)

  it('opens the week a summary covers', () => {
    expect(offsetForDate('week', '2026-12-14', monday)).toBe(-1)
    expect(reportWindow('week', -1, monday).start).toEqual(new Date(2026, 11, 14))
    expect(offsetForDate('week', '2026-12-20', monday)).toBe(-1)
    expect(offsetForDate('week', '2026-12-21', monday)).toBe(0)
    // Tapped a week later, it still opens the same week.
    expect(offsetForDate('week', '2026-12-14', new Date(2026, 11, 29))).toBe(-2)
  })

  it('follows the budget cycle start day', () => {
    const cycleStart = new Date(2026, 11, 25, 9, 0)
    const offset = offsetForDate('month', '2026-11-25', cycleStart, 25)
    expect(offset).toBe(-1)
    const window = reportWindow('month', offset, cycleStart, 25)
    expect(window.start).toEqual(new Date(2026, 10, 25))
    expect(window.end).toEqual(new Date(2026, 11, 25))
    expect(offsetForDate('month', '2026-12-01', new Date(2027, 0, 1), 1)).toBe(-1)
  })

  it('never points to the future', () => {
    expect(offsetForDate('week', '2027-01-04', monday)).toBe(0)
    expect(offsetForDate('year', '2025-06-01', monday)).toBe(-1)
  })
})

describe('weekDailyLimit', () => {
  const budget = {
    cycle: {
      key: '2026-12',
      startDay: 1,
      timezone: 'Asia/Ho_Chi_Minh',
      startDate: '2026-12-01',
      endDate: '2026-12-31',
      from: '',
      to: '',
    },
    today: {
      date: '2026-12-22',
      daysLeft: 10,
      spentMinor: '0',
      spentBeforeTodayMinor: '0',
      allowanceMinor: '120000',
      overMinor: '0',
      state: 'within' as const,
    },
  }
  const week = (start: Date) => ({
    period: 'week' as const,
    start,
    end: new Date(start.getFullYear(), start.getMonth(), start.getDate() + 7),
  })

  it('draws the allowance on weeks that overlap the cycle in progress', () => {
    expect(weekDailyLimit(week(new Date(2026, 11, 21)), budget)).toBe(120000)
    // 30/11 – 6/12 overlaps the cycle by six days.
    expect(weekDailyLimit(week(new Date(2026, 10, 30)), budget)).toBe(120000)
    expect(weekDailyLimit(week(new Date(2026, 10, 23)), budget)).toBeNull()
  })

  it('draws nothing without a limit or outside the week view', () => {
    expect(weekDailyLimit(week(new Date(2026, 11, 21)), null)).toBeNull()
    expect(
      weekDailyLimit(week(new Date(2026, 11, 21)), {
        ...budget,
        today: { ...budget.today, allowanceMinor: '0' },
      }),
    ).toBeNull()
    expect(
      weekDailyLimit({ ...week(new Date(2026, 11, 21)), period: 'month' as never }, budget),
    ).toBeNull()
  })
})
