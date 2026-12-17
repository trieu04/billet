import { describe, expect, it } from 'vitest'

import type { Expense } from '@/features/api/types'
import {
  formatJournalDay,
  groupExpensesByDay,
  journalWindowStartKey,
  parseJournalFocusDay,
  withFocusedDay,
} from './journal-model'

const expense = (id: string, occurredAt: string, amountMinor: string): Expense => ({
  id,
  amountMinor,
  occurredAt,
  currency: 'VND',
  occurredTimezone: 'Asia/Ho_Chi_Minh',
  categoryId: '1',
  mediaAssetId: null,
  caption: null,
  merchant: null,
  location: null,
  version: 1,
  createdAt: occurredAt,
  updatedAt: occurredAt,
})

describe('journal day shelves', () => {
  it('groups moments by local day and totals each shelf', () => {
    const groups = groupExpensesByDay([
      expense('3', '2026-10-20T12:00:00+07:00', '30000'),
      expense('2', '2026-10-20T08:00:00+07:00', '20000'),
      expense('1', '2026-10-19T18:00:00+07:00', '10000'),
    ])

    expect(groups.map(({ key, totalMinor }) => ({ key, totalMinor }))).toEqual([
      { key: '2026-10-20', totalMinor: '50000' },
      { key: '2026-10-19', totalMinor: '10000' },
    ])
  })

  it('uses conversational labels for recent days', () => {
    const today = new Date('2026-10-20T12:00:00+07:00')
    expect(formatJournalDay(new Date('2026-10-20T08:00:00+07:00'), today)).toBe('Hôm nay')
    expect(formatJournalDay(new Date('2026-10-19T08:00:00+07:00'), today)).toBe('Hôm qua')
  })
})

describe('opening a day from the calendar', () => {
  const today = new Date(2026, 11, 13, 9)

  it('accepts real past and present dates only', () => {
    expect(parseJournalFocusDay('2026-12-13', today)).toBe('2026-12-13')
    expect(parseJournalFocusDay('2026-02-28', today)).toBe('2026-02-28')
    expect(parseJournalFocusDay('2026-12-14', today)).toBeNull()
    expect(parseJournalFocusDay('2026-02-30', today)).toBeNull()
    expect(parseJournalFocusDay('13/12/2026', today)).toBeNull()
    expect(parseJournalFocusDay(['2026-12-13'], today)).toBeNull()
    expect(parseJournalFocusDay(undefined, today)).toBeNull()
  })

  it('keeps the recent two weeks and stretches back only for an older day', () => {
    expect(journalWindowStartKey('2026-12-13')).toBe('2026-11-30')
    expect(journalWindowStartKey('2026-12-13', '2026-12-05')).toBe('2026-11-30')
    expect(journalWindowStartKey('2026-12-13', '2026-09-02')).toBe('2026-09-02')
    expect(journalWindowStartKey('2026-03-05')).toBe('2026-02-20')
  })

  it('inserts an empty shelf for a focused day without moments, in date order', () => {
    const groups = groupExpensesByDay([
      expense('2', '2026-10-20T12:00:00+07:00', '20000'),
      expense('1', '2026-10-18T18:00:00+07:00', '10000'),
    ])
    const focused = withFocusedDay(groups, '2026-10-19')

    expect(focused.map((group) => group.key)).toEqual(['2026-10-20', '2026-10-19', '2026-10-18'])
    expect(focused[1]).toMatchObject({ expenses: [], totalMinor: '0' })
    expect(withFocusedDay(groups, '2026-10-01').at(-1)?.key).toBe('2026-10-01')
    expect(withFocusedDay(groups, '2026-10-20')).toBe(groups)
  })
})
