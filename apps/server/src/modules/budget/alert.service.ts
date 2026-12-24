import { Injectable, Logger } from '@nestjs/common'
import { InjectRepository } from '@nestjs/typeorm'
import { Repository } from 'typeorm'
import { CategoryService } from '../category/service'
import { NotificationsService } from '../notification/services/notification.service'
import { UserSettingsEntity } from '../user/entities/user-settings.entity'
import {
  type AlertThreshold,
  alertDeduplicationKey,
  budgetAlertMessage,
  reachedThreshold,
} from './alert-message'
import { BudgetService } from './service'

export const BUDGET_ALERT_TYPE = 'budget.alert'
const BUDGET_ALERT_ROUTE = '/statistics?period=month'

/** The saved state of an expense that may have pushed a budget over a threshold. */
export type BudgetAlertSignal = { currency: string; occurredAt: Date; categoryId: string }

type Scope = { key: string; categoryId: string | null; limit: bigint; spent: bigint }

/**
 * Sends the 80% and 100% budget alerts (BR-18) after an expense is saved. Runs after the
 * expense commit; failures are logged and never fail the save.
 */
@Injectable()
export class BudgetAlertService {
  private readonly logger = new Logger(BudgetAlertService.name)

  constructor(
    private readonly budgets: BudgetService,
    private readonly categories: CategoryService,
    private readonly notifications: NotificationsService,
    @InjectRepository(UserSettingsEntity)
    private readonly settings: Repository<UserSettingsEntity>,
  ) {}

  async afterExpenseSaved(userId: string, signal: BudgetAlertSignal): Promise<void> {
    try {
      await this.evaluate(userId, signal, new Date())
    } catch (error: unknown) {
      this.logger.warn(
        `Budget alert failed for user ${userId}: ${error instanceof Error ? error.name : 'unknown error'}`,
      )
    }
  }

  async evaluate(userId: string, signal: BudgetAlertSignal, now: Date): Promise<void> {
    const preferences = await this.settings.findOne({
      where: { userId },
      select: { budgetAlertsEnabled: true, notificationAmountsHidden: true },
    })
    if (preferences && !preferences.budgetAlertsEnabled) return

    const overview = await this.budgets.overview(userId, undefined, signal.currency, now)
    // Only the cycle in progress alerts; back-dated spending in a closed cycle does not.
    const at = signal.occurredAt.getTime()
    if (at < Date.parse(overview.cycle.from) || at >= Date.parse(overview.cycle.to)) return

    const scopes: Scope[] = []
    if (overview.limitMinor !== null)
      scopes.push({
        key: 'total',
        categoryId: null,
        limit: BigInt(overview.limitMinor),
        spent: BigInt(overview.spentMinor),
      })
    // A saved expense only counts towards its own category.
    const category = overview.categories.find((row) => row.categoryId === signal.categoryId)
    if (category)
      scopes.push({
        key: `category:${category.categoryId}`,
        categoryId: category.categoryId,
        limit: BigInt(category.limitMinor),
        spent: BigInt(category.spentMinor),
      })

    for (const scope of scopes) {
      const threshold = reachedThreshold(scope.spent, scope.limit)
      if (threshold === null) continue
      // After the 100% alert, falling back under it and rising again must not send 80%.
      if (
        threshold === 80 &&
        (await this.notifications.hasDeduplicationKey(
          userId,
          alertDeduplicationKey(scope.key, overview.month, 100),
        ))
      )
        continue
      await this.send(userId, scope, threshold, {
        cycleKey: overview.month,
        currency: overview.currency,
        daysLeft: overview.today?.daysLeft ?? 1,
        hideAmounts: preferences?.notificationAmountsHidden ?? false,
      })
    }
  }

  private async send(
    userId: string,
    scope: Scope,
    threshold: AlertThreshold,
    context: { cycleKey: string; currency: string; daysLeft: number; hideAmounts: boolean },
  ) {
    const categoryName = scope.categoryId
      ? (await this.categories.resolve(userId, scope.categoryId)).name
      : null
    const message = budgetAlertMessage({
      threshold,
      cycleKey: context.cycleKey,
      categoryName,
      limitMinor: scope.limit,
      spentMinor: scope.spent,
      daysLeft: context.daysLeft,
      currency: context.currency,
      hideAmounts: context.hideAmounts,
    })
    await this.notifications.create({
      userId,
      type: BUDGET_ALERT_TYPE,
      ...message,
      deduplicationKey: alertDeduplicationKey(scope.key, context.cycleKey, threshold),
      route: BUDGET_ALERT_ROUTE,
      metadata: { cycleKey: context.cycleKey, scope: scope.key, threshold },
    })
  }
}
