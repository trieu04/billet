import { Body, Controller, Delete, Get, Put, Query, UseGuards } from '@nestjs/common'
import { ApiBearerAuth, ApiOkResponse, ApiOperation, ApiTags } from '@nestjs/swagger'
import { CurrentUser } from '../auth/decorators/current-user.decorator'
import { JwtAuthGuard } from '../auth/guards/jwt-auth.guard'
import type { AuthUser } from '../auth/interface'
import { BudgetCycleQueryDto, BudgetOverviewResponseDto, BudgetQueryDto, SetBudgetDto } from './dto'
import { BudgetService } from './service'

@ApiTags('budgets')
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('budgets')
export class BudgetController {
  constructor(private readonly budgets: BudgetService) {}

  @Put()
  @ApiOperation({
    summary: 'Set a recurring spending budget',
    description:
      'Sets the authenticated account limit for the supplied budget cycle and currency. The limit repeats in later cycles until it is changed or removed.',
  })
  @ApiOkResponse({ type: BudgetOverviewResponseDto })
  set(@CurrentUser() u: AuthUser, @Body() b: SetBudgetDto) {
    return this.budgets.set(u.id, b.month, b.currency, b.limitMinor)
  }

  @Delete()
  @ApiOperation({
    summary: 'Remove a recurring spending budget',
    description:
      'Removes the limit from the supplied budget cycle on. Earlier cycles keep their limits.',
  })
  @ApiOkResponse({ type: BudgetOverviewResponseDto })
  clear(@CurrentUser() u: AuthUser, @Query() q: BudgetCycleQueryDto) {
    return this.budgets.clear(u.id, q.month, q.currency)
  }

  @Get()
  @ApiOperation({
    summary: 'Get a budget cycle overview',
    description:
      'Returns the limit in effect, spending within the cycle bounds in the account timezone and, for the cycle in progress, the daily allowance.',
  })
  @ApiOkResponse({ type: BudgetOverviewResponseDto })
  get(@CurrentUser() u: AuthUser, @Query() q: BudgetQueryDto) {
    return this.budgets.overview(u.id, q.month, q.currency)
  }
}
