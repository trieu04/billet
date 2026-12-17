import { Column, Entity, Index } from 'typeorm'
import { BaseEntity } from '../../../shared/entities/base.entity'

@Entity({ name: 'monthly_budgets' })
@Index(['userId', 'month', 'currency'], { unique: true })
export class MonthlyBudgetEntity extends BaseEntity {
  @Column({ type: 'bigint' }) userId: string
  /** First cycle (`YYYY-MM-01`, by cycle key) this limit applies to. */
  @Column({ type: 'date' }) month: string
  @Column({ length: 3 }) currency: string
  /** Null marks "no limit" from this cycle on. */
  @Column({ type: 'bigint', nullable: true }) limitMinor: string | null
}
