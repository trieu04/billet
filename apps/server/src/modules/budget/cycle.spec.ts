import {
  cycleByKey,
  cycleFor,
  daysBetween,
  localDateOf,
  shiftCycleKey,
  startOfLocalDay,
  todayPace,
} from './cycle'

describe('cycleFor', () => {
  it('uses the calendar month when cycles start on day 1', () => {
    expect(cycleFor('2026-12-15', 1)).toEqual({
      key: '2026-12',
      startDay: 1,
      startDate: '2026-12-01',
      endDate: '2026-12-31',
      nextStartDate: '2027-01-01',
    })
  })

  it.each([
    // startDay, date, key, startDate, endDate
    [27, '2026-12-15', '2026-12', '2026-11-27', '2026-12-26'],
    [27, '2026-12-27', '2027-01', '2026-12-27', '2027-01-26'],
    [27, '2026-11-26', '2026-11', '2026-10-27', '2026-11-26'],
    [15, '2026-12-14', '2026-11', '2026-11-15', '2026-12-14'],
    [15, '2026-12-15', '2026-12', '2026-12-15', '2027-01-14'],
    [16, '2026-12-16', '2027-01', '2026-12-16', '2027-01-15'],
    [16, '2026-12-15', '2026-12', '2026-11-16', '2026-12-15'],
    [28, '2027-02-28', '2027-03', '2027-02-28', '2027-03-27'],
    [28, '2027-03-01', '2027-03', '2027-02-28', '2027-03-27'],
    [28, '2028-02-29', '2028-03', '2028-02-28', '2028-03-27'],
    [10, '2027-01-05', '2026-12', '2026-12-10', '2027-01-09'],
  ])('startDay %i: %s belongs to %s (%s – %s)', (startDay, date, key, startDate, endDate) => {
    expect(cycleFor(date, startDay)).toMatchObject({ key, startDate, endDate })
  })

  it('round-trips through the cycle key and spans one month', () => {
    for (const startDay of [1, 5, 15, 16, 27, 28]) {
      for (const date of ['2026-01-01', '2026-02-28', '2026-07-16', '2026-12-31']) {
        const cycle = cycleFor(date, startDay)
        expect(cycleByKey(cycle.key, startDay)).toEqual(cycle)
        expect(date >= cycle.startDate && date <= cycle.endDate).toBe(true)
        expect(daysBetween(cycle.startDate, cycle.nextStartDate)).toBeGreaterThanOrEqual(28)
        expect(daysBetween(cycle.startDate, cycle.nextStartDate)).toBeLessThanOrEqual(31)
      }
    }
  })

  it('rejects start days outside 1–28 and malformed dates', () => {
    expect(() => cycleFor('2026-12-01', 0)).toThrow(RangeError)
    expect(() => cycleFor('2026-12-01', 29)).toThrow(RangeError)
    expect(() => cycleFor('2026-02-30', 1)).toThrow(RangeError)
    expect(() => cycleByKey('2026-13', 1)).toThrow(RangeError)
  })
})

describe('shiftCycleKey', () => {
  it('moves across years', () => {
    expect(shiftCycleKey('2026-12', 1)).toBe('2027-01')
    expect(shiftCycleKey('2027-01', -1)).toBe('2026-12')
  })
})

describe('startOfLocalDay', () => {
  it.each([
    ['2026-12-01', 'Asia/Ho_Chi_Minh', '2026-11-30T17:00:00.000Z'],
    ['2026-12-01', 'UTC', '2026-12-01T00:00:00.000Z'],
    ['2026-03-08', 'America/New_York', '2026-03-08T05:00:00.000Z'],
    ['2026-03-09', 'America/New_York', '2026-03-09T04:00:00.000Z'],
    ['2026-11-01', 'America/New_York', '2026-11-01T04:00:00.000Z'],
    ['2026-11-02', 'America/New_York', '2026-11-02T05:00:00.000Z'],
    ['2026-03-29', 'Europe/Berlin', '2026-03-28T23:00:00.000Z'],
    ['2026-03-30', 'Europe/Berlin', '2026-03-29T22:00:00.000Z'],
    ['2026-10-05', 'Australia/Sydney', '2026-10-04T13:00:00.000Z'],
  ])('%s in %s starts at %s', (date, timeZone, expected) => {
    expect(startOfLocalDay(date, timeZone).toISOString()).toBe(expected)
  })

  it('starts at the first existing instant when midnight is skipped by DST', () => {
    // Chile moves clocks from 00:00 to 01:00 on the first Sunday of September.
    const start = startOfLocalDay('2026-09-06', 'America/Santiago')
    expect(start.toISOString()).toBe('2026-09-06T04:00:00.000Z')
    expect(localDateOf(start, 'America/Santiago')).toBe('2026-09-06')
    expect(localDateOf(new Date(start.getTime() - 1), 'America/Santiago')).toBe('2026-09-05')
  })

  it('maps 23:30 on the last day of the month in Vietnam to that local day', () => {
    const instant = new Date('2026-12-31T16:30:00.000Z')
    expect(localDateOf(instant, 'Asia/Ho_Chi_Minh')).toBe('2026-12-31')
    expect(instant < startOfLocalDay('2027-01-01', 'Asia/Ho_Chi_Minh')).toBe(true)
    expect(instant >= startOfLocalDay('2026-12-01', 'Asia/Ho_Chi_Minh')).toBe(true)
  })
})

describe('todayPace', () => {
  const base = { limitMinor: 5_000_000n, spentBeforeTodayMinor: 1_400_000n, daysLeft: 12 }

  it('matches the acceptance scenario for startDay 27 on 15/12', () => {
    expect(todayPace({ ...base, spentTodayMinor: 0n })).toEqual({
      allowanceMinor: 300_000n,
      state: 'within',
      overMinor: 0n,
    })
    expect(todayPace({ ...base, spentTodayMinor: 250_000n })).toMatchObject({
      allowanceMinor: 300_000n,
      state: 'near',
    })
    expect(todayPace({ ...base, spentTodayMinor: 350_000n })).toEqual({
      allowanceMinor: 300_000n,
      state: 'over',
      overMinor: 50_000n,
    })
  })

  it('treats exactly 80% as within and exactly the allowance as near', () => {
    expect(todayPace({ ...base, spentTodayMinor: 240_000n }).state).toBe('within')
    expect(todayPace({ ...base, spentTodayMinor: 300_000n }).state).toBe('near')
  })

  it('rounds down to the minor unit', () => {
    expect(
      todayPace({ limitMinor: 100n, spentBeforeTodayMinor: 0n, spentTodayMinor: 0n, daysLeft: 3 })
        .allowanceMinor,
    ).toBe(33n)
  })

  it('gives the whole remainder on the last day of the cycle', () => {
    expect(todayPace({ ...base, daysLeft: 1, spentTodayMinor: 0n }).allowanceMinor).toBe(3_600_000n)
  })

  it('reports over with a zero allowance once the cycle limit is used up', () => {
    expect(todayPace({ ...base, spentBeforeTodayMinor: 5_100_000n, spentTodayMinor: 0n })).toEqual({
      allowanceMinor: 0n,
      state: 'over',
      overMinor: 0n,
    })
  })

  it('rejects an empty remainder of the cycle', () => {
    expect(() => todayPace({ ...base, daysLeft: 0, spentTodayMinor: 0n })).toThrow(RangeError)
  })
})
