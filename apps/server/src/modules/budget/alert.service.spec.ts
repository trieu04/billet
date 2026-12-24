import type { Repository } from 'typeorm'
import type { CategoryService } from '../category/service'
import type { NotificationsService } from '../notification/services/notification.service'
import type { UserSettingsEntity } from '../user/entities/user-settings.entity'
import { BudgetAlertService } from './alert.service'
import type { BudgetCategoryDto, BudgetOverviewResponseDto } from './dto'
import type { BudgetService } from './service'

// 15/12/2026 10:00 in Vietnam; cycle 2026-12 runs over December.
const NOW = new Date('2026-12-15T03:00:00.000Z')
const IN_CYCLE = new Date('2026-12-15T02:00:00.000Z')

function overview(input: {
  limitMinor?: string | null
  spentMinor?: string
  categories?: BudgetCategoryDto[]
}): BudgetOverviewResponseDto {
  const limitMinor = input.limitMinor === undefined ? '5000000' : input.limitMinor
  return {
    month: '2026-12',
    currency: 'VND',
    isSet: limitMinor !== null,
    limitMinor,
    effectiveFrom: limitMinor === null ? null : '2026-12',
    spentMinor: input.spentMinor ?? '0',
    remainingMinor: null,
    cycle: {
      key: '2026-12',
      startDay: 1,
      timezone: 'Asia/Ho_Chi_Minh',
      startDate: '2026-12-01',
      endDate: '2026-12-31',
      from: '2026-11-30T17:00:00.000Z',
      to: '2026-12-31T17:00:00.000Z',
    },
    today: {
      date: '2026-12-15',
      daysLeft: 17,
      spentMinor: '0',
      spentBeforeTodayMinor: '0',
      allowanceMinor: null,
      overMinor: null,
      state: null,
    },
    categories: input.categories ?? [],
  }
}

function setup(input: {
  overview: BudgetOverviewResponseDto
  settings?: { budgetAlertsEnabled: boolean; notificationAmountsHidden: boolean } | null
  sentKeys?: string[]
}) {
  const sent = new Set(input.sentKeys ?? [])
  const notifications = {
    create: jest.fn(async ({ deduplicationKey }: { deduplicationKey: string }) => {
      sent.add(deduplicationKey)
    }),
    hasDeduplicationKey: jest.fn(async (_userId: string, key: string) => sent.has(key)),
  }
  const budgets = { overview: jest.fn().mockResolvedValue(input.overview) }
  const categories = { resolve: jest.fn().mockResolvedValue({ id: '3', name: 'Ăn uống' }) }
  const settings = {
    findOne: jest
      .fn()
      .mockResolvedValue(
        input.settings === undefined
          ? { budgetAlertsEnabled: true, notificationAmountsHidden: false }
          : input.settings,
      ),
  }
  const service = new BudgetAlertService(
    budgets as unknown as BudgetService,
    categories as unknown as CategoryService,
    notifications as unknown as NotificationsService,
    settings as unknown as Repository<UserSettingsEntity>,
  )
  const keys = () =>
    notifications.create.mock.calls.map(
      ([call]) => (call as { deduplicationKey: string }).deduplicationKey,
    )
  return { service, notifications, budgets, keys }
}

const signal = { currency: 'VND', occurredAt: IN_CYCLE, categoryId: '3' }

describe('BudgetAlertService', () => {
  it('sends the 80% alert once per cycle', async () => {
    const { service, notifications, budgets } = setup({
      overview: overview({ spentMinor: '4000000' }),
    })
    await service.evaluate('1', signal, NOW)
    await service.evaluate('1', signal, NOW)

    expect(budgets.overview).toHaveBeenCalledWith('1', undefined, 'VND', NOW)
    expect(notifications.create).toHaveBeenCalledWith({
      userId: '1',
      type: 'budget.alert',
      title: 'Ngân sách tháng 12',
      body: 'Đã dùng 80% ngân sách tháng 12 · còn 1.000.000₫ cho 17 ngày',
      deduplicationKey: 'budget:total:2026-12:80',
      route: '/statistics?period=month',
      metadata: { cycleKey: '2026-12', scope: 'total', threshold: 80 },
    })
    // The second call is deduplicated by NotificationsService on the same key.
    expect(new Set(notifications.create.mock.calls.map(([call]) => call.deduplicationKey))).toEqual(
      new Set(['budget:total:2026-12:80']),
    )
  })

  it('sends only 100% when one expense jumps past both thresholds', async () => {
    const { service, keys } = setup({ overview: overview({ spentMinor: '6000000' }) })
    await service.evaluate('1', signal, NOW)
    expect(keys()).toEqual(['budget:total:2026-12:100'])
  })

  it('does not send 80% after 100% when an edit brings spending back down', async () => {
    const { service, keys } = setup({
      overview: overview({ spentMinor: '4500000' }),
      sentKeys: ['budget:total:2026-12:100'],
    })
    await service.evaluate('1', signal, NOW)
    expect(keys()).toEqual([])
  })

  it('alerts on the expense category but not on other categories', async () => {
    const { service, keys, notifications } = setup({
      overview: overview({
        limitMinor: null,
        categories: [
          {
            categoryId: '3',
            limitMinor: '1000000',
            effectiveFrom: '2026-12',
            spentMinor: '1040000',
            remainingMinor: '-40000',
          },
          {
            categoryId: '7',
            limitMinor: '1000000',
            effectiveFrom: '2026-12',
            spentMinor: '2000000',
            remainingMinor: '-1000000',
          },
        ],
      }),
    })
    await service.evaluate('1', signal, NOW)
    expect(keys()).toEqual(['budget:category:3:2026-12:100'])
    expect(notifications.create).toHaveBeenCalledWith(
      expect.objectContaining({
        title: 'Hạn mức Ăn uống',
        body: 'Đã vượt hạn mức Ăn uống tháng 12 · vượt 40.000₫',
      }),
    )
  })

  it('ignores back-dated spending in a closed cycle', async () => {
    const { service, keys } = setup({ overview: overview({ spentMinor: '6000000' }) })
    await service.evaluate(
      '1',
      { ...signal, occurredAt: new Date('2026-11-20T03:00:00.000Z') },
      NOW,
    )
    expect(keys()).toEqual([])
  })

  it('stays silent when alerts are turned off', async () => {
    const { service, budgets, keys } = setup({
      overview: overview({ spentMinor: '6000000' }),
      settings: { budgetAlertsEnabled: false, notificationAmountsHidden: false },
    })
    await service.evaluate('1', signal, NOW)
    expect(budgets.overview).not.toHaveBeenCalled()
    expect(keys()).toEqual([])
  })

  it('hides amounts when the account asks for it', async () => {
    const { service, notifications } = setup({
      overview: overview({ spentMinor: '4000000' }),
      settings: { budgetAlertsEnabled: true, notificationAmountsHidden: true },
    })
    await service.evaluate('1', signal, NOW)
    expect(notifications.create).toHaveBeenCalledWith(
      expect.objectContaining({ body: 'Bạn đã dùng 80% ngân sách tháng 12' }),
    )
  })

  it('never fails the expense save', async () => {
    const { service, budgets } = setup({ overview: overview({}) })
    budgets.overview.mockRejectedValueOnce(new Error('database down'))
    await expect(service.afterExpenseSaved('1', signal)).resolves.toBeUndefined()
  })
})
