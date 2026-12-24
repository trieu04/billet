/** First-run introduction and the "Bắt đầu với Billet" checklist (F5). */

export const INTRO_STEPS = 4

export type Habit = 'never' | 'lapsed' | 'otherApp' | 'notebook'

export const HABITS: { value: Habit; label: string }[] = [
  { value: 'never', label: 'Chưa từng ghi' },
  { value: 'lapsed', label: 'Từng ghi rồi bỏ' },
  { value: 'otherApp', label: 'Dùng app khác' },
  { value: 'notebook', label: 'Sổ tay hoặc Excel' },
]

/**
 * The introduction shows once per account, only to one that has not saved anything yet, and never
 * over a shared photo waiting to become an expense.
 */
export function shouldShowIntro(input: {
  introCompletedAt: string | null | undefined
  expenseCount: number
  doneOnDevice: boolean
  sharePending: boolean
}) {
  return (
    !input.introCompletedAt &&
    input.expenseCount === 0 &&
    !input.doneOnDevice &&
    !input.sharePending
  )
}

/** Closing words of the last screen; the answer stays on the device and only changes these. */
export function introEnding(habit: Habit | null) {
  switch (habit) {
    case 'never':
      return {
        title: 'Bắt đầu nhẹ thôi',
        body: 'Trả tiền xong thì chụp một tấm. Tổng, danh mục và biểu đồ để Billet lo.',
      }
    case 'lapsed':
      return {
        title: 'Lần này chỉ cần một tấm ảnh',
        body: 'Không cần ghi đủ từng khoản. Khoản nào chụp được thì Billet giữ giúp bạn.',
      }
    case 'otherApp':
      return {
        title: 'Nhanh hơn một chút',
        body: 'Chụp, nhập số tiền là xong. Danh mục được gợi ý từ những gì bạn đã chọn.',
      }
    case 'notebook':
      return {
        title: 'Để Billet cộng giúp bạn',
        body: 'Bạn chỉ chụp và nhập số tiền; tổng theo ngày, tháng và danh mục có sẵn.',
      }
    default:
      return {
        title: 'Sẵn sàng rồi',
        body: 'Khoảnh khắc đầu tiên chỉ mất vài giây.',
      }
  }
}

export type ChecklistKey = 'firstMoment' | 'budget' | 'reminder'

export type ChecklistItem = { key: ChecklistKey; label: string; done: boolean }

/** Each item follows the account's real data, so work done on another device counts too. */
export function checklistItems(input: {
  expenseCount: number
  budgetSet: boolean
  reminderEnabled: boolean
}): ChecklistItem[] {
  return [
    { key: 'firstMoment', label: 'Lưu khoảnh khắc đầu tiên', done: input.expenseCount > 0 },
    { key: 'budget', label: 'Đặt ngân sách tháng', done: input.budgetSet },
    { key: 'reminder', label: 'Bật nhắc ghi chép', done: input.reminderEnabled },
  ]
}

/** Short names for the collapsed line: "Còn: Đặt ngân sách". */
const SHORT: Record<ChecklistKey, string> = {
  budget: 'Đặt ngân sách',
  firstMoment: 'Lưu khoảnh khắc đầu',
  reminder: 'Bật nhắc',
}

export function checklistSummary(items: ChecklistItem[]) {
  const done = items.filter((item) => item.done).length
  const left = items.filter((item) => !item.done).map((item) => SHORT[item.key])
  return {
    done,
    total: items.length,
    progress: `${done}/${items.length}`,
    line: `Bắt đầu với Billet · ${done}/${items.length}${left.length ? ` · Còn: ${left.join(', ')}` : ''}`,
  }
}

export const BUDGET_INVITE_PAUSE_DAYS = 30

export type ChecklistView = 'hidden' | 'full' | 'collapsed' | 'celebrate' | 'budgetInvite'

/**
 * What the journal shows at the top. Hidden checklist: a one-line budget invite while there is no
 * limit, paused for 30 days each time it is closed. All done: one celebration, then nothing.
 */
export function checklistView(input: {
  items: ChecklistItem[]
  dismissedAt: string | null
  celebrated: boolean
  inviteClosedAt: string | null
  now: Date
}): ChecklistView {
  const budgetSet = input.items.find((item) => item.key === 'budget')?.done ?? false
  if (input.dismissedAt) {
    if (budgetSet) return 'hidden'
    if (!input.inviteClosedAt) return 'budgetInvite'
    const closed = Date.parse(input.inviteClosedAt)
    const pause = BUDGET_INVITE_PAUSE_DAYS * 24 * 60 * 60 * 1000
    return Number.isNaN(closed) || input.now.getTime() - closed >= pause ? 'budgetInvite' : 'hidden'
  }
  const done = input.items.filter((item) => item.done).length
  if (done === input.items.length) return input.celebrated ? 'hidden' : 'celebrate'
  return done > 0 ? 'collapsed' : 'full'
}
