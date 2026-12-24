import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger'
import { IsOptional, Matches } from 'class-validator'

const CYCLE_KEY = /^\d{4}-(0[1-9]|1[0-2])$/
const CURRENCY = /^[A-Z]{3}$/

export class BudgetQueryDto {
  @ApiPropertyOptional({
    example: '2026-12',
    description:
      'Budget cycle key. With a cycle start day other than 1, cycle 2026-12 may run from 27/11 to 26/12. Defaults to the cycle in progress.',
  })
  @IsOptional()
  @Matches(CYCLE_KEY)
  month?: string
  @ApiProperty({ example: 'VND' }) @Matches(CURRENCY) currency: string
}

export class BudgetCycleQueryDto {
  @ApiProperty({ example: '2026-12', description: 'Budget cycle key the change applies from.' })
  @Matches(CYCLE_KEY)
  month: string
  @ApiProperty({ example: 'VND' }) @Matches(CURRENCY) currency: string
}

export class SetBudgetDto extends BudgetCycleQueryDto {
  @ApiProperty({ type: String, pattern: '^[1-9]\\d*$', example: '5000000' })
  @Matches(/^[1-9]\d*$/)
  limitMinor: string
}

export class BudgetCycleDto {
  @ApiProperty({ example: '2026-12' }) key: string
  @ApiProperty({ minimum: 1, maximum: 28, example: 27 }) startDay: number
  @ApiProperty({ example: 'Asia/Ho_Chi_Minh' }) timezone: string
  @ApiProperty({ format: 'date', example: '2026-11-27', description: 'First local date.' })
  startDate: string
  @ApiProperty({ format: 'date', example: '2026-12-26', description: 'Last local date.' })
  endDate: string
  @ApiProperty({ format: 'date-time', description: 'Inclusive start instant.' }) from: string
  @ApiProperty({ format: 'date-time', description: 'Exclusive end instant.' }) to: string
}

export class BudgetTodayDto {
  @ApiProperty({ format: 'date', example: '2026-12-15' }) date: string
  @ApiProperty({ example: 12, description: 'Days left in the cycle, including today.' })
  daysLeft: number
  @ApiProperty({ type: String, pattern: '^\\d+$' }) spentMinor: string
  @ApiProperty({ type: String, pattern: '^\\d+$' }) spentBeforeTodayMinor: string
  @ApiProperty({
    type: String,
    nullable: true,
    description: 'Daily allowance, fixed for the day. Null when no limit is set.',
  })
  allowanceMinor: string | null
  @ApiProperty({ type: String, nullable: true, description: 'Spending above the allowance.' })
  overMinor: string | null
  @ApiProperty({ enum: ['within', 'near', 'over'], nullable: true })
  state: 'within' | 'near' | 'over' | null
}

export class BudgetCategoryDto {
  @ApiProperty({ example: '3' }) categoryId: string
  @ApiProperty({
    type: String,
    pattern: '^[1-9]\\d*$',
    description: 'Limit in effect for this cycle.',
  })
  limitMinor: string
  @ApiProperty({ example: '2026-10', description: 'Cycle the limit in effect was set from.' })
  effectiveFrom: string
  @ApiProperty({ type: String, pattern: '^\\d+$' }) spentMinor: string
  @ApiProperty({ type: String, description: 'Negative when spending is over the limit.' })
  remainingMinor: string
}

export class BudgetOverviewResponseDto {
  @ApiProperty({ example: '2026-12', description: 'Budget cycle key.' }) month: string
  @ApiProperty({ example: 'VND' }) currency: string
  @ApiProperty() isSet: boolean
  @ApiProperty({ type: String, nullable: true, description: 'Limit in effect for this cycle.' })
  limitMinor: string | null
  @ApiProperty({
    type: String,
    nullable: true,
    example: '2026-10',
    description: 'Cycle the limit in effect was set from.',
  })
  effectiveFrom: string | null
  @ApiProperty({ type: String, pattern: '^\\d+$' }) spentMinor: string
  @ApiProperty({ type: String, nullable: true }) remainingMinor: string | null
  @ApiProperty({ type: BudgetCycleDto }) cycle: BudgetCycleDto
  @ApiProperty({
    type: BudgetTodayDto,
    nullable: true,
    description: 'Present only for the cycle in progress.',
  })
  today: BudgetTodayDto | null
  @ApiProperty({
    type: [BudgetCategoryDto],
    description: 'Categories with a limit in effect for this cycle, with their spending.',
  })
  categories: BudgetCategoryDto[]
}
