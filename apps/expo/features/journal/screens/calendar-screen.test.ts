import { describe, expect, it } from 'vitest'

import type { Calendar } from '@/features/api/types'
import {
  buildCalendar,
  defaultCalendarSelection,
  resolveCalendarPress,
  timelineParams,
} from './calendar-model'

const october: Calendar = {
  month: '2026-10',
  currency: 'VND',
  totalMinor: '24000',
  count: 1,
  days: [
    {
      date: '2026-10-02',
      totalMinor: '24000',
      count: 1,
      representativeMediaId: null,
      mediaAssetIds: [],
    },
  ],
}

describe('buildCalendar', () => {
  it('uses only the five calendar rows October 2026 needs', () => {
    expect(buildCalendar('2026-10', october, new Date(2026, 9, 17))).toHaveLength(35)
  })

  it('keeps zero-expense dates as real interactive day models', () => {
    const emptyDay = buildCalendar('2026-10', october, new Date(2026, 9, 17)).find(
      (day) => day.date === '2026-10-01',
    )
    expect(emptyDay).toMatchObject({ day: 1, count: 0, totalMinor: '0' })
  })

  it('marks future dates so the UI can render them as muted cells', () => {
    const days = buildCalendar('2026-10', october, new Date(2026, 9, 17))
    expect(days.find((day) => day.date === '2026-10-18')).toMatchObject({ future: true })
  })

  it('keeps one spending dot per expense while limiting the visible photo stack to two', () => {
    const busyDayCalendar: Calendar = {
      ...october,
      count: 5,
      days: [
        {
          ...october.days[0],
          count: 5,
          representativeMediaId: '13',
          mediaAssetIds: ['13', '12', '11'],
        },
      ],
    }
    const busyDay = buildCalendar('2026-10', busyDayCalendar, new Date(2026, 9, 17)).find(
      (day) => day.date === '2026-10-02',
    )

    expect(busyDay?.dots).toHaveLength(5)
    expect(busyDay?.photos).toHaveLength(2)
    expect(busyDay?.photos?.map((photo) => photo.mediaAssetId)).toEqual(['13', '12'])
  })
})

describe('calendar day press', () => {
  const days = buildCalendar('2026-10', october, new Date(2026, 9, 17))
  const day = (date: string) => days.find((item) => item.date === date)!

  it('selects a past day on the first tap', () => {
    expect(resolveCalendarPress(day('2026-10-02'), '2026-10-17')).toBe('select')
  })

  it('opens the timeline when the selected day is tapped again', () => {
    expect(resolveCalendarPress(day('2026-10-02'), '2026-10-02')).toBe('open')
  })

  it('also opens an empty selected day, which the timeline shows as an empty shelf', () => {
    expect(resolveCalendarPress(day('2026-10-01'), '2026-10-01')).toBe('open')
  })

  it('ignores future days and blank padding cells', () => {
    expect(resolveCalendarPress(day('2026-10-18'), '2026-10-18')).toBe('none')
    expect(resolveCalendarPress({}, null)).toBe('none')
  })

  it('makes every open of the same day a distinct timeline request', () => {
    expect(timelineParams('2026-10-02', 1)).toEqual({ at: '1', day: '2026-10-02' })
    expect(timelineParams('2026-10-02', 2)).not.toEqual(timelineParams('2026-10-02', 1))
  })
})

describe('default calendar selection', () => {
  it('starts on the latest day with moments when today is empty', () => {
    const days = buildCalendar('2026-10', october, new Date(2026, 9, 17))
    expect(defaultCalendarSelection(days, '2026-10-17')?.date).toBe('2026-10-02')
  })

  it('starts on today when today has moments', () => {
    const calendar: Calendar = {
      ...october,
      days: [...october.days, { ...october.days[0], date: '2026-10-17' }],
    }
    const days = buildCalendar('2026-10', calendar, new Date(2026, 9, 17))
    expect(defaultCalendarSelection(days, '2026-10-17')?.date).toBe('2026-10-17')
  })

  it('falls back to today in an empty month', () => {
    const days = buildCalendar('2026-10', { ...october, days: [] }, new Date(2026, 9, 17))
    expect(defaultCalendarSelection(days, '2026-10-17')?.date).toBe('2026-10-17')
  })
})
