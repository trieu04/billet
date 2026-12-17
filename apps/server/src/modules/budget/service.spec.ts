import type { DataSource, FindOperator, Repository } from 'typeorm'
import type { UserSettingsEntity } from '../user/entities/user-settings.entity'
import type { MonthlyBudgetEntity } from './entities/monthly-budget.entity'
import { BudgetService } from './service'

type Marker = Pick<MonthlyBudgetEntity, 'userId' | 'month' | 'currency' | 'limitMinor'>
type Totals = { spent: string; before_today: string; today: string }

function setup(input: {
  settings?: { timezone: string; budgetCycleStartDay: number } | null
  markers?: Marker[]
  totals?: Totals
}) {
  const markers: Marker[] = [...(input.markers ?? [])]
  const budgets = {
    findOne: jest.fn(
      async ({
        where,
      }: {
        where: { userId: string; currency: string; month: FindOperator<string> }
      }) =>
        markers
          .filter(
            (row) =>
              row.userId === where.userId &&
              row.currency === where.currency &&
              row.month <= (where.month.value as string),
          )
          .sort((a, b) => b.month.localeCompare(a.month))[0] ?? null,
    ),
    findOneBy: jest.fn(
      async (where: Pick<Marker, 'userId' | 'month' | 'currency'>) =>
        markers.find(
          (row) =>
            row.userId === where.userId &&
            row.month === where.month &&
            row.currency === where.currency,
        ) ?? null,
    ),
    create: jest.fn((row: Omit<Marker, 'limitMinor'>) => ({ ...row, limitMinor: null })),
    save: jest.fn(async (row: Marker) => {
      if (!markers.includes(row)) markers.push(row)
      return row
    }),
  }
  const settings = {
    findOne: jest
      .fn()
      .mockResolvedValue(
        input.settings === undefined
          ? { timezone: 'Asia/Ho_Chi_Minh', budgetCycleStartDay: 1 }
          : input.settings,
      ),
  }
  const db = {
    query: jest
      .fn()
      .mockResolvedValue([input.totals ?? { spent: '0', before_today: '0', today: '0' }]),
  }
  const service = new BudgetService(
    budgets as unknown as Repository<MonthlyBudgetEntity>,
    settings as unknown as Repository<UserSettingsEntity>,
    db as unknown as DataSource,
  )
  return { service, budgets, db, markers }
}

// 15/12/2026 10:00 in Vietnam.
const NOW = new Date('2026-12-15T03:00:00.000Z')

describe('BudgetService.overview', () => {
  it('computes the acceptance scenario for a cycle starting on day 27', async () => {
    const { service, db } = setup({
      settings: { timezone: 'Asia/Ho_Chi_Minh', budgetCycleStartDay: 27 },
      markers: [{ userId: '1', month: '2026-12-01', currency: 'VND', limitMinor: '5000000' }],
      totals: { spent: '1650000', before_today: '1400000', today: '250000' },
    })

    const overview = await service.overview('1', undefined, 'VND', NOW)

    expect(overview).toEqual({
      month: '2026-12',
      currency: 'VND',
      isSet: true,
      limitMinor: '5000000',
      effectiveFrom: '2026-12',
      spentMinor: '1650000',
      remainingMinor: '3350000',
      cycle: {
        key: '2026-12',
        startDay: 27,
        timezone: 'Asia/Ho_Chi_Minh',
        startDate: '2026-11-27',
        endDate: '2026-12-26',
        from: '2026-11-26T17:00:00.000Z',
        to: '2026-12-26T17:00:00.000Z',
      },
      today: {
        date: '2026-12-15',
        daysLeft: 12,
        spentMinor: '250000',
        spentBeforeTodayMinor: '1400000',
        allowanceMinor: '300000',
        overMinor: '0',
        state: 'near',
      },
    })
    expect(db.query).toHaveBeenCalledWith(expect.any(String), [
      '1',
      'VND',
      new Date('2026-11-26T17:00:00.000Z'),
      new Date('2026-12-26T17:00:00.000Z'),
      new Date('2026-12-14T17:00:00.000Z'),
      new Date('2026-12-15T17:00:00.000Z'),
    ])
  })

  it('bounds calendar cycles by local midnight so 23:30 on the last day stays in the month', async () => {
    const { service, db } = setup({})
    await service.overview('1', '2026-12', 'VND', NOW)
    const [, params] = db.query.mock.calls[0] as [string, unknown[]]
    const lateExpense = new Date('2026-12-31T16:30:00.000Z')
    expect(lateExpense >= (params[2] as Date) && lateExpense < (params[3] as Date)).toBe(true)
    expect(params[3]).toEqual(new Date('2026-12-31T17:00:00.000Z'))
  })

  it('repeats the latest limit into later cycles', async () => {
    const { service } = setup({
      markers: [{ userId: '1', month: '2026-12-01', currency: 'VND', limitMinor: '5000000' }],
    })
    const january = await service.overview('1', '2027-01', 'VND', NOW)
    expect(january).toMatchObject({ isSet: true, limitMinor: '5000000', effectiveFrom: '2026-12' })
    expect(january.today).toBeNull()
  })

  it('removes the limit from a cycle on while earlier cycles keep theirs', async () => {
    const { service } = setup({
      markers: [{ userId: '1', month: '2026-12-01', currency: 'VND', limitMinor: '5000000' }],
    })
    const cleared = await service.clear('1', '2027-01', 'VND')
    expect(cleared).toMatchObject({
      isSet: false,
      limitMinor: null,
      effectiveFrom: null,
      remainingMinor: null,
    })
    expect(await service.overview('1', '2026-12', 'VND', NOW)).toMatchObject({
      isSet: true,
      limitMinor: '5000000',
    })
    expect(await service.overview('1', '2027-03', 'VND', NOW)).toMatchObject({ isSet: false })
  })

  it('reports no allowance when no limit is set', async () => {
    const { service } = setup({ totals: { spent: '50000', before_today: '0', today: '50000' } })
    const overview = await service.overview('1', undefined, 'VND', NOW)
    expect(overview).toMatchObject({ isSet: false, limitMinor: null, remainingMinor: null })
    expect(overview.today).toMatchObject({ allowanceMinor: null, state: null, daysLeft: 17 })
  })

  it('only reads limits and spending of the requesting account and currency', async () => {
    const { service, db } = setup({
      markers: [
        { userId: '2', month: '2026-12-01', currency: 'VND', limitMinor: '9000000' },
        { userId: '1', month: '2026-12-01', currency: 'USD', limitMinor: '500' },
      ],
    })
    expect(await service.overview('1', undefined, 'VND', NOW)).toMatchObject({ isSet: false })
    expect(db.query.mock.calls[0]?.[1]).toEqual(expect.arrayContaining(['1', 'VND']))
  })

  it('falls back to the default cycle when the account has no settings row', async () => {
    const { service } = setup({ settings: null })
    expect((await service.overview('1', undefined, 'VND', NOW)).cycle).toMatchObject({
      key: '2026-12',
      startDay: 1,
      timezone: 'Asia/Ho_Chi_Minh',
    })
  })
})

describe('BudgetService.set', () => {
  it('replaces the marker for the same cycle instead of adding one', async () => {
    const { service, markers } = setup({})
    await service.set('1', '2026-12', 'VND', '1000')
    await service.set('1', '2026-12', 'VND', '2000')
    expect(markers).toEqual([
      { userId: '1', month: '2026-12-01', currency: 'VND', limitMinor: '2000' },
    ])
  })
})
