import {
  Body,
  Controller,
  Delete,
  Get,
  HttpCode,
  Param,
  Patch,
  Post,
  Query,
  UseGuards,
} from '@nestjs/common'
import {
  ApiBearerAuth,
  ApiCreatedResponse,
  ApiExtraModels,
  ApiNoContentResponse,
  ApiOkResponse,
  ApiOperation,
  ApiTags,
} from '@nestjs/swagger'
import { ParseBigIntPipe } from '../../shared/pipes/parse-bigint.pipe'
import { CurrentUser } from '../auth/decorators/current-user.decorator'
import { JwtAuthGuard } from '../auth/guards/jwt-auth.guard'
import type { AuthUser } from '../auth/interface'
import {
  CalendarHistoryQueryDto,
  CalendarQueryDto,
  CreateExpenseDto,
  ExpenseCalendarHistoryResponseDto,
  ExpenseCalendarResponseDto,
  ExpenseListResponseDto,
  ExpenseMapQueryDto,
  ExpenseMapResponseDto,
  ExpensePlaceDto,
  ExpensePlacesQueryDto,
  ExpenseQueryDto,
  ExpenseResponseDto,
  FieldProvenanceDto,
  UpdateExpenseDto,
} from './dto'
import { ExpenseService } from './service'
@ApiTags('expenses')
@ApiExtraModels(FieldProvenanceDto)
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('expenses')
export class ExpenseController {
  constructor(private readonly expenses: ExpenseService) {}
  @Post()
  @ApiOperation({
    summary: 'Create an expense',
    description:
      'Adds an expense to the authenticated account. Reusing the same idempotency key returns the original expense instead of creating a duplicate. Photo suggestion fields (`inferenceId`, `imageType`, `personalChoiceId`, `placeKey`, `merchantKey`, `fieldProvenance`) are validated against the account and feed the learner after the expense is saved.',
  })
  @ApiCreatedResponse({ type: ExpenseResponseDto })
  create(@CurrentUser() u: AuthUser, @Body() b: CreateExpenseDto) {
    return this.expenses.create(u.id, b)
  }
  @Get()
  @ApiOperation({
    summary: 'List expenses',
    description:
      'Returns the authenticated account expenses using cursor pagination. Optional filters narrow both the page and `totals`: date range, currency, words (`q`, accent- and case-insensitive), categories, amount range, photo, and place. `limit=0` returns only `totals`.',
  })
  @ApiOkResponse({ type: ExpenseListResponseDto })
  list(@CurrentUser() u: AuthUser, @Query() q: ExpenseQueryDto) {
    return this.expenses.list(u.id, q)
  }
  @Get('places')
  @ApiOperation({
    summary: 'List frequent places',
    description:
      'Returns the places the authenticated account spends at most often, by expense count, for the place filter. A place is the learning `merchantKey`, or the normalized merchant name when there is none.',
  })
  @ApiOkResponse({ type: [ExpensePlaceDto] })
  places(@CurrentUser() u: AuthUser, @Query() q: ExpensePlacesQueryDto) {
    return this.expenses.places(u.id, q)
  }
  @Get('map')
  @ApiOperation({
    summary: 'List expenses for the map',
    description:
      'Returns expenses in the range that were saved with coordinates, newest first, at most 1,000 points; `truncated` says more exist. Coordinates are only those the user stored.',
  })
  @ApiOkResponse({ type: ExpenseMapResponseDto })
  map(@CurrentUser() u: AuthUser, @Query() q: ExpenseMapQueryDto) {
    return this.expenses.map(u.id, q)
  }
  @Get('calendar/history')
  @ApiOperation({
    summary: 'Get calendar spending history',
    description:
      'Returns every calendar month from the earliest expense through the supplied month, including empty months in between.',
  })
  @ApiOkResponse({ type: ExpenseCalendarHistoryResponseDto })
  calendarHistory(@CurrentUser() u: AuthUser, @Query() q: CalendarHistoryQueryDto) {
    return this.expenses.calendarHistory(u.id, q.throughMonth, q.currency, q.timezone)
  }
  @Get('calendar')
  @ApiOperation({
    summary: 'Get monthly calendar spending',
    description:
      'Groups expense totals by local calendar day for the supplied month, currency, and timezone.',
  })
  @ApiOkResponse({ type: ExpenseCalendarResponseDto })
  calendar(@CurrentUser() u: AuthUser, @Query() q: CalendarQueryDto) {
    return this.expenses.calendar(u.id, q.month, q.currency, q.timezone)
  }
  @Get(':id')
  @ApiOperation({
    summary: 'Get an expense',
    description: 'Returns one expense owned by the authenticated account.',
  })
  @ApiOkResponse({ type: ExpenseResponseDto })
  find(@CurrentUser() u: AuthUser, @Param('id', ParseBigIntPipe) id: string) {
    return this.expenses.find(u.id, id)
  }
  @Patch(':id')
  @ApiOperation({
    summary: 'Update an expense',
    description:
      'Updates an expense owned by the authenticated account when the supplied version matches the current record.',
  })
  @ApiOkResponse({ type: ExpenseResponseDto })
  update(
    @CurrentUser() u: AuthUser,
    @Param('id', ParseBigIntPipe) id: string,
    @Body() b: UpdateExpenseDto,
  ) {
    return this.expenses.update(u.id, id, b)
  }
  @Delete(':id')
  @HttpCode(204)
  @ApiOperation({
    summary: 'Delete an expense',
    description: 'Soft-deletes one expense owned by the authenticated account.',
  })
  @ApiNoContentResponse()
  remove(@CurrentUser() u: AuthUser, @Param('id', ParseBigIntPipe) id: string) {
    return this.expenses.remove(u.id, id)
  }
}
