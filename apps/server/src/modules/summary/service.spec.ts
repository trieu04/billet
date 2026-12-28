import type { DataSource, Repository } from 'typeorm'
import type { NotificationsService } from '../notification/services/notification.service'
import type { ReportService } from '../report/service'
import type { UserSettingsEntity } from '../user/entities/user-settings.entity'
import type { SummaryScheduleEntity } from './entities/summary-schedule.entity'
import { SummaryService } from './service'

type Settings = Pick<
  UserSettingsEntity,
  | 'userId'
  | 'summaryEnabled'
  | 'timezone'
  | 'budgetCycleStartDay'
  | 'defaultCurrency'
  | 'notificationAmountsHidden'
>

const MONDAY_RUN = new Date('2026-12-21T02:00:00Z') // 09:00 in Ho Chi Minh

function setup(options: {
  settings?: Partial<Settings> | null
  claimed?: { kind: 'week' | 'cycle'; nextRunAt: Date }[]
  pending?: { kind: 'week' | 'cycle'; scheduleId: string | null }[]
  count?: number
}) {
  const settings: Settings | null =
    options.settings === null
      ? null
      : {
          userId: '7',
          summaryEnabled: true,
          timezone: 'Asia/Ho_Chi_Minh',
          budgetCycleStartDay: 1,
          defaultCurrency: 'VND',
          notificationAmountsHidden: false,
          ...options.settings,
        }
  const queries: string[] = []
  const db = {
    query: jest.fn((sql: string, _params?: unknown[]) => {
      queries.push(sql)
      if (sql.includes('CROSS JOIN'))
        return Promise.resolve(
          (options.pending ?? []).map((row) => ({
            userId: '7',
            timezone: 'Asia/Ho_Chi_Minh',
            startDay: 1,
            ...row,
          })),
        )
      if (sql.includes('WITH claimed'))
        return Promise.resolve(
          (options.claimed ?? []).map((row, index) => ({
            id: String(index + 1),
            userId: '7',
            ...row,
          })),
        )
      return Promise.resolve([])
    }),
  }
  const execute = jest.fn().mockResolvedValue({})
  type InsertBuilder = {
    insert: () => InsertBuilder
    values: jest.Mock
    orIgnore: () => InsertBuilder
    execute: jest.Mock
  }
  const insertBuilder: InsertBuilder = {
    insert: () => insertBuilder,
    values: jest.fn(() => insertBuilder),
    orIgnore: () => insertBuilder,
    execute,
  }
  const schedules = {
    update: jest.fn().mockResolvedValue({}),
    delete: jest.fn().mockResolvedValue({}),
    createQueryBuilder: () => insertBuilder,
  }
  const settingsRepo = { findOneBy: jest.fn().mockResolvedValue(settings) }
  const reports = {
    get: jest.fn().mockResolvedValue({
      currency: 'VND',
      totalMinor: '1250000',
      count: options.count ?? 14,
      comparison: { changePercent: -12.4 },
      categories: [{ name: 'Ăn uống' }],
    }),
  }
  const notifications = { create: jest.fn().mockResolvedValue({}) }
  const service = new SummaryService(
    schedules as unknown as Repository<SummaryScheduleEntity>,
    settingsRepo as unknown as Repository<UserSettingsEntity>,
    reports as unknown as ReportService,
    notifications as unknown as NotificationsService,
    db as unknown as DataSource,
  )
  return { service, schedules, insertBuilder, reports, notifications, queries }
}

describe('SummaryService', () => {
  it('sends the previous week with its key, route and comparison range', async () => {
    const { service, reports, notifications, schedules } = setup({
      claimed: [{ kind: 'week', nextRunAt: MONDAY_RUN }],
    })
    await service.runDue(new Date('2026-12-21T02:00:30Z'))
    expect(reports.get).toHaveBeenCalledWith('7', {
      from: '2026-12-13T17:00:00.000Z',
      to: '2026-12-20T17:00:00.000Z',
      compareFrom: '2026-12-06T17:00:00.000Z',
      compareTo: '2026-12-13T17:00:00.000Z',
      currency: 'VND',
      timezone: 'Asia/Ho_Chi_Minh',
      granularity: 'day',
    })
    expect(notifications.create).toHaveBeenCalledWith({
      userId: '7',
      type: 'summary.week',
      title: 'Tuần 14/12 – 20/12',
      body: 'Đã chi 1.250.000₫ · 14 khoảnh khắc · nhiều nhất cho Ăn uống · ít hơn tuần trước 12%',
      deduplicationKey: 'summary:week:2026-W51',
      route: '/statistics?period=week&date=2026-12-14',
      metadata: { periodKey: '2026-W51', startDate: '2026-12-14', endDate: '2026-12-20' },
    })
    expect(schedules.update).toHaveBeenCalledWith('1', {
      nextRunAt: new Date('2026-12-28T02:00:00Z'),
      leaseExpiresAt: null,
      lastPeriodKey: '2026-W51',
    })
  })

  it('sends the closed cycle with amounts hidden', async () => {
    const { service, notifications } = setup({
      settings: { notificationAmountsHidden: true },
      claimed: [{ kind: 'cycle', nextRunAt: new Date('2027-01-01T02:00:00Z') }],
    })
    await service.runDue(new Date('2027-01-01T02:01:00Z'))
    expect(notifications.create).toHaveBeenCalledWith(
      expect.objectContaining({
        type: 'summary.cycle',
        deduplicationKey: 'summary:cycle:2026-12',
        route: '/statistics?period=month&date=2026-12-01',
        body: '14 khoảnh khắc đã ghi · nhiều nhất cho Ăn uống · ít hơn kỳ trước 12%',
      }),
    )
  })

  it('sends nothing for a period without expenses but still moves on', async () => {
    const { service, notifications, schedules } = setup({
      count: 0,
      claimed: [{ kind: 'week', nextRunAt: MONDAY_RUN }],
    })
    await service.runDue(new Date('2026-12-21T02:01:00Z'))
    expect(notifications.create).not.toHaveBeenCalled()
    expect(schedules.update).toHaveBeenCalledWith(
      '1',
      expect.objectContaining({ lastPeriodKey: '2026-W51' }),
    )
  })

  it('skips a run more than a day late', async () => {
    const { service, reports, schedules } = setup({
      claimed: [{ kind: 'week', nextRunAt: MONDAY_RUN }],
    })
    await service.runDue(new Date('2026-12-22T03:00:00Z'))
    expect(reports.get).not.toHaveBeenCalled()
    expect(schedules.update).toHaveBeenCalledWith(
      '1',
      expect.objectContaining({ nextRunAt: new Date('2026-12-28T02:00:00Z') }),
    )
  })

  it('skips a run whose day no longer starts a cycle after a start day change', async () => {
    const { service, reports, schedules } = setup({
      settings: { budgetCycleStartDay: 15 },
      claimed: [{ kind: 'cycle', nextRunAt: new Date('2027-01-01T02:00:00Z') }],
    })
    await service.runDue(new Date('2027-01-01T02:01:00Z'))
    expect(reports.get).not.toHaveBeenCalled()
    expect(schedules.update).toHaveBeenCalledWith('1', {
      nextRunAt: new Date('2027-01-15T02:00:00Z'),
      leaseExpiresAt: null,
    })
  })

  it('drops the schedule when summaries were turned off', async () => {
    const { service, schedules, reports } = setup({
      settings: { summaryEnabled: false },
      claimed: [{ kind: 'week', nextRunAt: MONDAY_RUN }],
    })
    await service.runDue(new Date('2026-12-21T02:01:00Z'))
    expect(schedules.delete).toHaveBeenCalledWith('1')
    expect(reports.get).not.toHaveBeenCalled()
  })

  it('creates missing schedules and moves changed ones', async () => {
    const { service, insertBuilder, schedules, queries } = setup({
      pending: [
        { kind: 'week', scheduleId: null },
        { kind: 'cycle', scheduleId: '9' },
      ],
    })
    await service.runDue(new Date('2026-12-18T00:00:00Z'))
    expect(insertBuilder.values).toHaveBeenCalledWith({
      userId: '7',
      kind: 'week',
      nextRunAt: new Date('2026-12-21T02:00:00Z'),
    })
    expect(schedules.update).toHaveBeenCalledWith('9', {
      nextRunAt: new Date('2027-01-01T02:00:00Z'),
    })
    expect(queries.some((sql) => sql.includes('DELETE FROM summary_schedules'))).toBe(true)
    expect(queries.some((sql) => sql.includes('FOR UPDATE SKIP LOCKED'))).toBe(true)
  })

  it('keeps going when one summary fails', async () => {
    const { service, reports, notifications } = setup({
      claimed: [
        { kind: 'week', nextRunAt: new Date('2027-01-04T02:00:00Z') },
        { kind: 'week', nextRunAt: new Date('2027-01-04T02:00:00Z') },
      ],
    })
    reports.get.mockRejectedValueOnce(new Error('db down'))
    jest.spyOn(service['logger'], 'error').mockImplementation(() => undefined)
    await service.runDue(new Date('2027-01-04T02:01:00Z'))
    expect(notifications.create).toHaveBeenCalledTimes(1)
  })
})
