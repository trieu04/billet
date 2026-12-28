import { Injectable } from '@nestjs/common'
import { InjectRepository } from '@nestjs/typeorm'
import { DataSource, LessThanOrEqual, Repository } from 'typeorm'
import { UserSettingsEntity } from '../user/entities/user-settings.entity'
import {
  type BudgetCycle,
  addDays,
  cycleByKey,
  cycleFor,
  daysBetween,
  isValidCycleStartDay,
  localDateOf,
  startOfLocalDay,
  todayPace,
} from './cycle'
import type { BudgetOverviewResponseDto, BudgetTodayDto } from './dto'
import { MonthlyBudgetEntity } from './entities/monthly-budget.entity'

const DEFAULT_TIMEZONE = 'Asia/Ho_Chi_Minh'

type AccountCycleSettings = { timezone: string; startDay: number }

@Injectable()
export class BudgetService {
  constructor(
    @InjectRepository(MonthlyBudgetEntity)
    private readonly budgets: Repository<MonthlyBudgetEntity>,
    @InjectRepository(UserSettingsEntity)
    private readonly settings: Repository<UserSettingsEntity>,
    private readonly db: DataSource,
  ) {}

  /** Sets the limit for cycle `month` and every later cycle until the next change. */
  async set(userId: string, month: string, currency: string, limitMinor: string) {
    await this.writeMarker(userId, month, currency, limitMinor)
    return this.overview(userId, month, currency)
  }

  /** Removes the limit from cycle `month` on; earlier cycles keep theirs. */
  async clear(userId: string, month: string, currency: string) {
    await this.writeMarker(userId, month, currency, null)
    return this.overview(userId, month, currency)
  }

  async overview(
    userId: string,
    month: string | undefined,
    currency: string,
    now = new Date(),
  ): Promise<BudgetOverviewResponseDto> {
    const { timezone, startDay } = await this.cycleSettings(userId)
    const today = localDateOf(now, timezone)
    const current = cycleFor(today, startDay)
    const cycle = month ? cycleByKey(month, startDay) : current
    const from = startOfLocalDay(cycle.startDate, timezone)
    const to = startOfLocalDay(cycle.nextStartDate, timezone)
    const inProgress = cycle.key === current.key
    const todayFrom = startOfLocalDay(today, timezone)
    const todayTo = startOfLocalDay(addDays(today, 1), timezone)

    const [marker, totals] = await Promise.all([
      this.budgets.findOne({
        where: { userId, currency, month: LessThanOrEqual(`${cycle.key}-01`) },
        order: { month: 'DESC' },
      }),
      this.db.query<{ spent: string; before_today: string; today: string }[]>(
        `SELECT coalesce(sum(amount_minor),0)::text spent,
          coalesce(sum(amount_minor) FILTER (WHERE occurred_at < $5),0)::text before_today,
          coalesce(sum(amount_minor) FILTER (WHERE occurred_at >= $5 AND occurred_at < $6),0)::text today
        FROM expenses
        WHERE user_id=$1 AND currency=$2 AND deleted_at IS NULL AND occurred_at >= $3 AND occurred_at < $4`,
        [userId, currency, from, to, todayFrom, todayTo],
      ),
    ])
    const spent = BigInt(totals[0]?.spent ?? '0')
    const limit = marker?.limitMinor == null ? null : BigInt(marker.limitMinor)

    return {
      month: cycle.key,
      currency,
      isSet: limit !== null,
      limitMinor: limit?.toString() ?? null,
      effectiveFrom: limit === null ? null : (marker?.month.slice(0, 7) ?? null),
      spentMinor: spent.toString(),
      remainingMinor: limit === null ? null : (limit - spent).toString(),
      cycle: {
        key: cycle.key,
        startDay,
        timezone,
        startDate: cycle.startDate,
        endDate: cycle.endDate,
        from: from.toISOString(),
        to: to.toISOString(),
      },
      today: inProgress
        ? buildToday(today, cycle, limit, {
            beforeToday: BigInt(totals[0]?.before_today ?? '0'),
            today: BigInt(totals[0]?.today ?? '0'),
          })
        : null,
    }
  }

  private async writeMarker(
    userId: string,
    month: string,
    currency: string,
    limitMinor: string | null,
  ) {
    const date = `${month}-01`
    let row = await this.budgets.findOneBy({ userId, month: date, currency })
    row ??= this.budgets.create({ userId, month: date, currency })
    row.limitMinor = limitMinor
    await this.budgets.save(row)
  }

  private async cycleSettings(userId: string): Promise<AccountCycleSettings> {
    const row = await this.settings.findOne({
      where: { userId },
      select: { timezone: true, budgetCycleStartDay: true },
    })
    return {
      timezone: row?.timezone || DEFAULT_TIMEZONE,
      startDay: row && isValidCycleStartDay(row.budgetCycleStartDay) ? row.budgetCycleStartDay : 1,
    }
  }
}

function buildToday(
  date: string,
  cycle: BudgetCycle,
  limit: bigint | null,
  spent: { beforeToday: bigint; today: bigint },
): BudgetTodayDto {
  const daysLeft = daysBetween(date, cycle.nextStartDate)
  const pace =
    limit === null
      ? null
      : todayPace({
          limitMinor: limit,
          spentBeforeTodayMinor: spent.beforeToday,
          spentTodayMinor: spent.today,
          daysLeft,
        })
  return {
    date,
    daysLeft,
    spentMinor: spent.today.toString(),
    spentBeforeTodayMinor: spent.beforeToday.toString(),
    allowanceMinor: pace?.allowanceMinor.toString() ?? null,
    overMinor: pace?.overMinor.toString() ?? null,
    state: pace?.state ?? null,
  }
}
