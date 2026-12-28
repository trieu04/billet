import { Module } from '@nestjs/common'
import { TypeOrmModule } from '@nestjs/typeorm'
import { AuthModule } from '../auth/module'
import { CategoryModule } from '../category/module'
import { NotificationsModule } from '../notification/module'
import { UserSettingsEntity } from '../user/entities/user-settings.entity'
import { BudgetAlertService } from './alert.service'
import { BudgetController } from './controller'
import { CategoryBudgetEntity } from './entities/category-budget.entity'
import { MonthlyBudgetEntity } from './entities/monthly-budget.entity'
import { BudgetService } from './service'

/** Public boundary for other modules: `BudgetAlertService`. */
@Module({
  imports: [
    TypeOrmModule.forFeature([MonthlyBudgetEntity, CategoryBudgetEntity, UserSettingsEntity]),
    AuthModule,
    CategoryModule,
    NotificationsModule,
  ],
  controllers: [BudgetController],
  providers: [BudgetService, BudgetAlertService],
  exports: [BudgetAlertService],
})
export class BudgetModule {}
