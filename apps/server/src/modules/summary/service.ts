import { Injectable, Logger, OnModuleDestroy, OnModuleInit } from '@nestjs/common'
import { InjectRepository } from '@nestjs/typeorm'
import { DataSource, Repository } from 'typeorm'
import { addDays, localDateOf, startOfLocalDay } from '../budget/cycle'
import { NotificationsService } from '../notification/services/notification.service'
import { ReportService } from '../report/service'
import { UserSettingsEntity } from '../user/entities/user-settings.entity'
import { SummaryScheduleEntity } from './entities/summary-schedule.entity'
import { summaryMessage } from './message'
import {
  MAX_RUN_DELAY_MS,
  nextSummaryRun,
  summaryDeduplicationKey,
  summaryPeriod,
  type SummaryKind,
  type SummaryPeriod,
} from './schedule'

const LEASE = '5 minutes'
const BATCH = 50

/** Opens Statistics on the summarized period: the app turns `date` into the period holding it. */
export function summaryRoute(period: Pick<SummaryPeriod, 'kind' | 'startDate'>) {
  const view = period.kind === 'week' ? 'week' : 'month'
  return `/statistics?period=${view}&date=${period.startDate}`
}

type ClaimedSchedule = { id: string; userId: string; kind: SummaryKind; nextRunAt: Date }
type PendingSchedule = {
  userId: string
  timezone: string
  startDay: number
  kind: SummaryKind
  scheduleId: string | null
}

/**
 * Weekly and per-cycle spending summaries (FR-28). Runs on the same one-minute loop as
 * reminders; due rows are claimed with a lease under `FOR UPDATE SKIP LOCKED`, so more than one
 * process can run it, and the notification deduplication key keeps a retried run from sending
 * twice.
 */
@Injectable()
export class SummaryService implements OnModuleInit, OnModuleDestroy {
  private readonly logger = new Logger(SummaryService.name)
  private timer?: NodeJS.Timeout
  constructor(
    @InjectRepository(SummaryScheduleEntity)
    private readonly schedules: Repository<SummaryScheduleEntity>,
    @InjectRepository(UserSettingsEntity) private readonly settings: Repository<UserSettingsEntity>,
    private readonly reports: ReportService,
    private readonly notifications: NotificationsService,
    private readonly db: DataSource,
  ) {}

  onModuleInit() {
    this.timer = setInterval(() => {
      this.runDue().catch((error: unknown) => this.logger.error('Summary run failed', error))
    }, 60_000)
    this.timer.unref()
  }

  onModuleDestroy() {
    if (this.timer) clearInterval(this.timer)
  }

  async runDue(now = new Date()) {
    await this.reconcile(now)
    for (const schedule of await this.claimDue(now)) {
      try {
        await this.process(schedule, now)
      } catch (error) {
        // The lease expires and a later run retries; deduplication prevents a second push.
        this.logger.error(`Summary ${schedule.kind} failed for user ${schedule.userId}`, error)
      }
    }
  }

  /**
   * Creates schedules for users who turned summaries on, moves future runs when the timezone or
   * cycle start day changed, and drops schedules of users who turned them off. A run already due
   * is left for `process`, which re-checks it against the current settings.
   */
  private async reconcile(now: Date) {
    const pending = await this.db.query<PendingSchedule[]>(
      `SELECT us.user_id::text AS "userId", us.timezone, us.budget_cycle_start_day AS "startDay",
              k.kind, s.id::text AS "scheduleId"
         FROM user_settings us
        CROSS JOIN (VALUES ('week'), ('cycle')) AS k(kind)
         LEFT JOIN summary_schedules s ON s.user_id = us.user_id AND s.kind = k.kind
        WHERE us.summary_enabled = true
          AND (s.id IS NULL OR (us.updated_at > s.updated_at AND s.next_run_at > $1))
        LIMIT 500`,
      [now],
    )
    for (const row of pending) {
      const nextRunAt = nextSummaryRun(
        row.kind,
        { timeZone: row.timezone, startDay: row.startDay },
        now,
      )
      if (row.scheduleId) {
        // `update` always writes, so `updated_at` moves past the settings change.
        await this.schedules.update(row.scheduleId, { nextRunAt })
      } else {
        await this.schedules
          .createQueryBuilder()
          .insert()
          .values({ userId: row.userId, kind: row.kind, nextRunAt })
          .orIgnore()
          .execute()
      }
    }
    await this.db.query(
      `DELETE FROM summary_schedules
        WHERE user_id NOT IN (SELECT user_id FROM user_settings WHERE summary_enabled = true)`,
    )
  }

  private async claimDue(now: Date) {
    const rows = await this.db.query<
      { id: string; userId: string; kind: SummaryKind; nextRunAt: Date | string }[]
    >(
      `WITH claimed AS (
         UPDATE summary_schedules SET lease_expires_at = now() + interval '${LEASE}'
          WHERE id IN (
            SELECT id FROM summary_schedules
             WHERE next_run_at <= $1 AND (lease_expires_at IS NULL OR lease_expires_at < now())
             ORDER BY next_run_at
             LIMIT ${BATCH}
             FOR UPDATE SKIP LOCKED)
          RETURNING id::text AS id, user_id::text AS "userId", kind, next_run_at AS "nextRunAt")
       SELECT * FROM claimed`,
      [now],
    )
    return rows.map<ClaimedSchedule>((row) => ({ ...row, nextRunAt: new Date(row.nextRunAt) }))
  }

  private async process(schedule: ClaimedSchedule, now: Date) {
    const settings = await this.settings.findOneBy({ userId: schedule.userId })
    if (!settings?.summaryEnabled) {
      await this.schedules.delete(schedule.id)
      return
    }
    const rule = { timeZone: settings.timezone, startDay: settings.budgetCycleStartDay }
    // The period follows the day the run was planned for, not the day it ran.
    const period = summaryPeriod(
      schedule.kind,
      localDateOf(schedule.nextRunAt, rule.timeZone),
      rule.startDay,
    )
    const late = now.getTime() - schedule.nextRunAt.getTime() > MAX_RUN_DELAY_MS
    if (period && !late) await this.send(settings, period)
    await this.schedules.update(schedule.id, {
      nextRunAt: nextSummaryRun(schedule.kind, rule, now),
      leaseExpiresAt: null,
      ...(period ? { lastPeriodKey: period.key } : {}),
    })
  }

  private async send(settings: UserSettingsEntity, period: SummaryPeriod) {
    const timeZone = settings.timezone
    const from = startOfLocalDay(period.startDate, timeZone)
    const report = await this.reports.get(settings.userId, {
      from: from.toISOString(),
      to: startOfLocalDay(addDays(period.endDate, 1), timeZone).toISOString(),
      compareFrom: startOfLocalDay(period.previousStartDate, timeZone).toISOString(),
      compareTo: from.toISOString(),
      currency: settings.defaultCurrency,
      timezone: timeZone,
      granularity: 'day',
    })
    if (report.count === 0) return
    const message = summaryMessage({
      kind: period.kind,
      startDate: period.startDate,
      endDate: period.endDate,
      totalMinor: BigInt(report.totalMinor),
      count: report.count,
      currency: report.currency,
      topCategory: report.categories[0]?.name ?? null,
      changePercent: report.comparison.changePercent,
      hideAmounts: settings.notificationAmountsHidden,
    })
    await this.notifications.create({
      userId: settings.userId,
      type: `summary.${period.kind}`,
      ...message,
      deduplicationKey: summaryDeduplicationKey(period),
      route: summaryRoute(period),
      metadata: { periodKey: period.key, startDate: period.startDate, endDate: period.endDate },
    })
  }
}
