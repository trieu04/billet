import { Check, Column, Entity, JoinColumn, OneToOne } from 'typeorm'
import { BaseEntity } from '../../../shared/entities/base.entity'
import { UserEntity } from './user.entity'

export enum Appearance {
  System = 'system',
  Light = 'light',
  Dark = 'dark',
}

@Entity({ name: 'user_settings' })
@Check('CHK_user_settings_budget_cycle_start_day', '"budget_cycle_start_day" BETWEEN 1 AND 28')
export class UserSettingsEntity extends BaseEntity {
  @Column({ type: 'bigint', unique: true })
  userId: string

  @OneToOne(() => UserEntity, { onDelete: 'CASCADE' })
  @JoinColumn({ name: 'user_id' })
  user: UserEntity

  @Column({ length: 3, default: 'VND' })
  defaultCurrency: string

  @Column({ length: 64, default: 'Asia/Ho_Chi_Minh' })
  timezone: string

  @Column({ length: 16, default: 'vi' })
  locale: string

  @Column({ type: 'enum', enum: Appearance, default: Appearance.System })
  appearance: Appearance

  @Column({ default: false })
  reminderEnabled: boolean

  @Column({ type: 'time', nullable: true })
  reminderTime: string | null

  /** Photo expense suggestions; when off, clients send no images and the server calls no provider. */
  @Column({ default: true })
  suggestionsEnabled: boolean

  /** Learn personal choices and rules from saved expenses. */
  @Column({ default: true })
  ruleLearningEnabled: boolean

  /** Use a coarse device location (placeKey) for suggestions. Opt-in. */
  @Column({ default: false })
  suggestionLocationEnabled: boolean

  /** Day of the month (1–28) on which a budget cycle starts, in the account timezone. */
  @Column({ type: 'smallint', default: 1 })
  budgetCycleStartDay: number

  /** Send push alerts at 80% and 100% of a budget limit. */
  @Column({ default: true })
  budgetAlertsEnabled: boolean

  /** Send weekly and per-cycle spending summaries. */
  @Column({ default: false })
  summaryEnabled: boolean

  /** Leave amounts out of push notification text. */
  @Column({ default: false })
  notificationAmountsHidden: boolean

  @Column({ type: 'timestamptz', nullable: true })
  introCompletedAt: Date | null

  @Column({ type: 'timestamptz', nullable: true })
  checklistDismissedAt: Date | null
}
