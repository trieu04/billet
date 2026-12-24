import { describe, expect, it } from 'vitest'

import {
  checklistItems,
  checklistSummary,
  checklistView,
  introEnding,
  shouldShowIntro,
} from './onboarding-model'

describe('shouldShowIntro', () => {
  const base = { introCompletedAt: null, expenseCount: 0, doneOnDevice: false, sharePending: false }

  it('shows for an account with nothing saved and no intro yet', () => {
    expect(shouldShowIntro(base)).toBe(true)
  })

  it('stays away once done, once anything is saved, or over a pending share', () => {
    expect(shouldShowIntro({ ...base, introCompletedAt: '2026-12-18T02:00:00Z' })).toBe(false)
    expect(shouldShowIntro({ ...base, expenseCount: 1 })).toBe(false)
    expect(shouldShowIntro({ ...base, doneOnDevice: true })).toBe(false)
    expect(shouldShowIntro({ ...base, sharePending: true })).toBe(false)
  })
})

describe('introEnding', () => {
  it('changes only the words with the habit answer', () => {
    expect(introEnding('lapsed').title).toBe('Lần này chỉ cần một tấm ảnh')
    expect(introEnding(null).title).toBe('Sẵn sàng rồi')
  })
})

describe('checklist', () => {
  const now = new Date('2026-12-18T05:00:00Z')
  const view = (
    progress: { expenseCount: number; budgetSet: boolean; reminderEnabled: boolean },
    extra: Partial<Parameters<typeof checklistView>[0]> = {},
  ) =>
    checklistView({
      items: checklistItems(progress),
      dismissedAt: null,
      celebrated: false,
      inviteClosedAt: null,
      now,
      ...extra,
    })

  it('derives each item from real data and summarises what is left', () => {
    const items = checklistItems({ expenseCount: 2, budgetSet: false, reminderEnabled: true })
    expect(items.map((item) => item.done)).toEqual([true, false, true])
    expect(checklistSummary(items)).toMatchObject({
      progress: '2/3',
      line: 'Bắt đầu với Billet · 2/3 · Còn: Đặt ngân sách',
    })
  })

  it('is full before anything is done and collapses after the first item', () => {
    expect(view({ expenseCount: 0, budgetSet: false, reminderEnabled: false })).toBe('full')
    expect(view({ expenseCount: 1, budgetSet: false, reminderEnabled: false })).toBe('collapsed')
  })

  it('celebrates once when all three are done', () => {
    const all = { expenseCount: 1, budgetSet: true, reminderEnabled: true }
    expect(view(all)).toBe('celebrate')
    expect(view(all, { celebrated: true })).toBe('hidden')
  })

  it('turns into a budget invite after hiding, paused 30 days when closed', () => {
    const progress = { expenseCount: 1, budgetSet: false, reminderEnabled: false }
    const dismissedAt = '2026-12-01T00:00:00Z'
    expect(view(progress, { dismissedAt })).toBe('budgetInvite')
    expect(view(progress, { dismissedAt, inviteClosedAt: '2026-12-10T00:00:00Z' })).toBe('hidden')
    expect(view(progress, { dismissedAt, inviteClosedAt: '2026-11-17T00:00:00Z' })).toBe(
      'budgetInvite',
    )
    expect(view({ ...progress, budgetSet: true }, { dismissedAt })).toBe('hidden')
  })
})
