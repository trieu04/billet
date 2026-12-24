import { Injectable } from '@nestjs/common'
import { InjectRepository } from '@nestjs/typeorm'
import { DataSource, LessThanOrEqual, Repository } from 'typeorm'
import { CategoryService } from '../category/service'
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
import type { BudgetCategoryDto, BudgetOverviewResponseDto, BudgetTodayDto } from './dto'
import { CategoryBudgetEntity } from './entities/category-budget.entity'
import { MonthlyBudgetEntity } from './entities/monthly-budget.entity'

const DEFAULT_TIMEZONE = 'Asia/Ho_Chi_Minh'

type AccountCycleSettings = { timezone: string; startDay: number }

type CategoryLimitRow = {
  category_id: string
  limit_minor: string
  effective_from: string
  spent: string
}

@Injectable()
export class BudgetService {
  constructor(
    @InjectRepository(MonthlyBudgetEntity)
    private readonly budgets: Repository<MonthlyBudgetEntity>,
    @InjectRepository(CategoryBudgetEntity)
    private readonly categoryBudgets: Repository<CategoryBudgetEntity>,
    @InjectRepository(UserSettingsEntity)
    private readonly settings: Repository<UserSettingsEntity>,
    private readonly categories: CategoryService,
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

  /** Sets a category limit for cycle `month` and every later cycle until the next change. */
  async setCategory(
    userId: string,
    categoryId: string,
    month: string,
    currency: string,
    limitMinor: string,
  ) {
    await this.writeCategoryMarker(userId, categoryId, month, currency, limitMinor)
    return this.overview(userId, month, currency)
  }

  /** Removes a category limit from cycle `month` on; earlier cycles keep theirs. */
  async clearCategory(userId: string, categoryId: string, month: string, currency: string) {
    await this.writeCategoryMarker(userId, categoryId, month, currency, null)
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

    const [marker, totals, categoryRows] = await Promise.all([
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
      // Latest marker per category at or before this cycle; archived categories are skipped.
      this.db.query<CategoryLimitRow[]>(
        `WITH limits AS (
          SELECT DISTINCT ON (cb.category_id) cb.category_id, cb.limit_minor, cb.effective_month
          FROM category_budgets cb
          JOIN categories c ON c.id = cb.category_id AND c.active
            AND (c.user_id IS NULL OR c.user_id = cb.user_id)
          WHERE cb.user_id=$1 AND cb.currency=$2 AND cb.effective_month <= $3::date
          ORDER BY cb.category_id, cb.effective_month DESC
        )
        SELECT l.category_id::text category_id, l.limit_minor::text limit_minor,
          to_char(l.effective_month, 'YYYY-MM') effective_from,
          coalesce(sum(e.amount_minor),0)::text spent
        FROM limits l
        LEFT JOIN expenses e ON e.category_id = l.category_id AND e.user_id=$1 AND e.currency=$2
          AND e.deleted_at IS NULL AND e.occurred_at >= $4 AND e.occurred_at < $5
        WHERE l.limit_minor IS NOT NULL
        GROUP BY l.category_id, l.limit_minor, l.effective_month
        ORDER BY l.category_id`,
        [userId, currency, `${cycle.key}-01`, from, to],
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
      categories: categoryRows.map(toCategoryDto),
    }
  }

  private async writeCategoryMarker(
    userId: string,
    categoryId: string,
    month: string,
    currency: string,
    limitMinor: string | null,
  ) {
    // Only the user's own or system categories can carry a limit.
    const category = await this.categories.resolve(userId, categoryId)
    const effectiveMonth = `${month}-01`
    let row = await this.categoryBudgets.findOneBy({
      userId,
      categoryId: category.id,
      currency,
      effectiveMonth,
    })
    row ??= this.categoryBudgets.create({
      userId,
      categoryId: category.id,
      currency,
      effectiveMonth,
    })
    row.limitMinor = limitMinor
    await this.categoryBudgets.save(row)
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

function toCategoryDto(row: CategoryLimitRow): BudgetCategoryDto {
  const limit = BigInt(row.limit_minor)
  const spent = BigInt(row.spent)
  return {
    categoryId: row.category_id,
    limitMinor: limit.toString(),
    effectiveFrom: row.effective_from,
    spentMinor: spent.toString(),
    remainingMinor: (limit - spent).toString(),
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
