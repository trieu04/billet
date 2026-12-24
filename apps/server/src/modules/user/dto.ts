import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger'
import {
  IsBoolean,
  IsEnum,
  IsIn,
  IsInt,
  IsOptional,
  IsString,
  Matches,
  Max,
  MaxLength,
  Min,
  ValidateIf,
} from 'class-validator'
import { Appearance } from './entities/user-settings.entity'

export class UserResponseDto {
  @ApiProperty({ example: 'ntdm11' })
  username: string

  @ApiProperty({ type: String, pattern: '^[1-9]\\d*$', example: '42' })
  id: string

  @ApiProperty({ example: 'trieu@example.com' })
  email: string

  @ApiProperty({ example: true })
  emailVerified: boolean

  @ApiPropertyOptional({ nullable: true, example: '+84901234567' })
  phoneNumber: string | null

  @ApiProperty({ example: false })
  phoneNumberVerified: boolean

  @ApiProperty({ example: 'Trieu' })
  displayName: string

  @ApiProperty({ format: 'date-time', example: '2026-01-01T00:00:00.000Z' })
  createdAt: string
}

export class UpdateSettingsDto {
  @ApiPropertyOptional({ example: 'VND', enum: ['VND', 'USD', 'EUR', 'JPY'] })
  @IsOptional()
  @IsIn(['VND', 'USD', 'EUR', 'JPY'])
  @Matches(/^[A-Z]{3}$/)
  defaultCurrency?: string
  @ApiPropertyOptional({ example: 'Asia/Ho_Chi_Minh' })
  @IsOptional()
  @IsString()
  @MaxLength(64)
  timezone?: string
  @ApiPropertyOptional({ example: 'vi' }) @IsOptional() @IsString() @MaxLength(16) locale?: string
  @ApiPropertyOptional({ enum: Appearance })
  @IsOptional()
  @IsEnum(Appearance)
  appearance?: Appearance
  @ApiPropertyOptional() @IsOptional() @IsBoolean() reminderEnabled?: boolean
  @ApiPropertyOptional({ example: '20:00', nullable: true })
  @ValidateIf((_object, value) => value !== undefined && value !== null)
  @Matches(/^([01]\d|2[0-3]):[0-5]\d$/)
  reminderTime?: string | null
  @ApiPropertyOptional({ description: 'Enable photo expense suggestions.' })
  @IsOptional()
  @IsBoolean()
  suggestionsEnabled?: boolean
  @ApiPropertyOptional({ description: 'Learn personal choices and rules from saved expenses.' })
  @IsOptional()
  @IsBoolean()
  ruleLearningEnabled?: boolean
  @ApiPropertyOptional({ description: 'Use a coarse device location (placeKey) for suggestions.' })
  @IsOptional()
  @IsBoolean()
  suggestionLocationEnabled?: boolean
  @ApiPropertyOptional({
    minimum: 1,
    maximum: 28,
    example: 27,
    description: 'Day of the month on which a budget cycle starts, in the account timezone.',
  })
  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(28)
  budgetCycleStartDay?: number
  @ApiPropertyOptional({ description: 'Send push alerts at 80% and 100% of a budget limit.' })
  @IsOptional()
  @IsBoolean()
  budgetAlertsEnabled?: boolean
  @ApiPropertyOptional({ description: 'Send weekly and per-cycle spending summaries.' })
  @IsOptional()
  @IsBoolean()
  summaryEnabled?: boolean
  @ApiPropertyOptional({ description: 'Leave amounts out of push notification text.' })
  @IsOptional()
  @IsBoolean()
  notificationAmountsHidden?: boolean
  @ApiPropertyOptional({
    description:
      'Mark the first-run introduction as finished (true) or show it again (false). The server records the time.',
  })
  @IsOptional()
  @IsBoolean()
  introCompleted?: boolean
  @ApiPropertyOptional({
    description:
      'Hide the "Bắt đầu với Billet" checklist (true) or show it again (false). The server records the time.',
  })
  @IsOptional()
  @IsBoolean()
  checklistDismissed?: boolean
}

export class UpdateProfileDto {
  @ApiProperty({ example: 'Nguyễn Trí' })
  @IsString()
  @MaxLength(100)
  @Matches(/\S/, { message: 'displayName must not be blank' })
  displayName: string
}

export class AccountDeletionRequestResponseDto {
  @ApiProperty({ description: 'Short-lived, single-purpose code to pass to DELETE /profile' })
  confirmationCode: string
  @ApiProperty({ example: 300, description: 'Seconds until the code expires' })
  expiresIn: number
}

export class DeleteAccountDto {
  @ApiProperty({ description: 'Code returned by POST /profile/deletion-request' })
  @IsString()
  @MaxLength(2048)
  @Matches(/\S/, { message: 'confirmationCode must not be blank' })
  confirmationCode: string
}

export class SettingsOptionsResponseDto {
  @ApiProperty({ enum: ['VND', 'USD', 'EUR', 'JPY'], isArray: true })
  currencies: string[]

  @ApiProperty({ enum: Appearance, isArray: true })
  appearances: Appearance[]
}
export class UserSettingsResponseDto {
  @ApiProperty() id: string
  @ApiProperty() defaultCurrency: string
  @ApiProperty() timezone: string
  @ApiProperty() locale: string
  @ApiProperty({ enum: Appearance }) appearance: Appearance
  @ApiProperty() reminderEnabled: boolean
  @ApiProperty({ nullable: true }) reminderTime: string | null
  @ApiProperty({ default: true }) suggestionsEnabled: boolean
  @ApiProperty({ default: true }) ruleLearningEnabled: boolean
  @ApiProperty({ default: false }) suggestionLocationEnabled: boolean
  @ApiProperty({ default: 1, minimum: 1, maximum: 28 }) budgetCycleStartDay: number
  @ApiProperty({ default: true }) budgetAlertsEnabled: boolean
  @ApiProperty({ default: false }) summaryEnabled: boolean
  @ApiProperty({ default: false }) notificationAmountsHidden: boolean
  @ApiProperty({ type: String, format: 'date-time', nullable: true })
  introCompletedAt: string | null
  @ApiProperty({ type: String, format: 'date-time', nullable: true })
  checklistDismissedAt: string | null
}
export class ProfileResponseDto extends UserResponseDto {
  @ApiProperty({ type: UserSettingsResponseDto }) settings: UserSettingsResponseDto
  @ApiProperty() expenseCount: number
}
