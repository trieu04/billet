import { Module } from '@nestjs/common'
import { TypeOrmModule } from '@nestjs/typeorm'
import { NotificationsModule } from '../notification/module'
import { ReportModule } from '../report/module'
import { UserSettingsEntity } from '../user/entities/user-settings.entity'
import { SummaryScheduleEntity } from './entities/summary-schedule.entity'
import { SummaryService } from './service'

@Module({
  imports: [
    TypeOrmModule.forFeature([SummaryScheduleEntity, UserSettingsEntity]),
    NotificationsModule,
    ReportModule,
  ],
  providers: [SummaryService],
  exports: [SummaryService],
})
export class SummaryModule {}
