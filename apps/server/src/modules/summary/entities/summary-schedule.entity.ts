import { Column, Entity, Unique } from 'typeorm'
import { BaseEntity } from '../../../shared/entities/base.entity'
import type { SummaryKind } from '../schedule'

@Entity({ name: 'summary_schedules' })
@Unique('uq_summary_schedules_kind', ['userId', 'kind'])
export class SummaryScheduleEntity extends BaseEntity {
  @Column({ type: 'bigint' }) userId: string
  @Column({ type: 'varchar', length: 8 }) kind: SummaryKind
  @Column({ type: 'timestamptz' }) nextRunAt: Date
  /** Key of the last period handled (sent or skipped), such as `2026-W51` or `2026-12`. */
  @Column({ type: 'varchar', length: 16, nullable: true }) lastPeriodKey: string | null
  @Column({ type: 'timestamptz', nullable: true }) leaseExpiresAt: Date | null
}
