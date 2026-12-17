import type { MigrationInterface, QueryRunner } from 'typeorm'

export class AddBudgetCycleAndOnboarding1793564800000 implements MigrationInterface {
  name = 'AddBudgetCycleAndOnboarding1793564800000'

  async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`ALTER TABLE "user_settings"
      ADD COLUMN "budget_cycle_start_day" smallint NOT NULL DEFAULT 1,
      ADD COLUMN "budget_alerts_enabled" boolean NOT NULL DEFAULT true,
      ADD COLUMN "summary_enabled" boolean NOT NULL DEFAULT false,
      ADD COLUMN "notification_amounts_hidden" boolean NOT NULL DEFAULT false,
      ADD COLUMN "intro_completed_at" TIMESTAMP WITH TIME ZONE,
      ADD COLUMN "checklist_dismissed_at" TIMESTAMP WITH TIME ZONE,
      ADD CONSTRAINT "CHK_user_settings_budget_cycle_start_day"
        CHECK ("budget_cycle_start_day" BETWEEN 1 AND 28)`)
    await queryRunner.query(
      `ALTER TABLE "monthly_budgets" ALTER COLUMN "limit_minor" DROP NOT NULL`,
    )
  }

  async down(queryRunner: QueryRunner): Promise<void> {
    // Empty "no limit" markers have no equivalent in the previous schema.
    await queryRunner.query(`DELETE FROM "monthly_budgets" WHERE "limit_minor" IS NULL`)
    await queryRunner.query(`ALTER TABLE "monthly_budgets" ALTER COLUMN "limit_minor" SET NOT NULL`)
    await queryRunner.query(`ALTER TABLE "user_settings"
      DROP CONSTRAINT "CHK_user_settings_budget_cycle_start_day",
      DROP COLUMN "checklist_dismissed_at",
      DROP COLUMN "intro_completed_at",
      DROP COLUMN "notification_amounts_hidden",
      DROP COLUMN "summary_enabled",
      DROP COLUMN "budget_alerts_enabled",
      DROP COLUMN "budget_cycle_start_day"`)
  }
}
