import { Column, Entity, Index } from 'typeorm'
import { BaseEntity } from '../../../shared/entities/base.entity'

@Entity({ name: 'category_budgets' })
@Index(['userId', 'categoryId', 'currency', 'effectiveMonth'], { unique: true })
export class CategoryBudgetEntity extends BaseEntity {
  @Column({ type: 'bigint' }) userId: string
  @Column({ type: 'bigint' }) categoryId: string
  @Column({ length: 3 }) currency: string
  /** First cycle (`YYYY-MM-01`, by cycle key) this limit applies to. */
  @Column({ type: 'date' }) effectiveMonth: string
  /** Null marks "no limit" from this cycle on. */
  @Column({ type: 'bigint', nullable: true }) limitMinor: string | null
}
