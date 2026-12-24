import type { MigrationInterface, QueryRunner } from 'typeorm'

export class AddSummarySchedules1793824000000 implements MigrationInterface {
  name = 'AddSummarySchedules1793824000000'

  async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`
      CREATE TABLE "summary_schedules" (
        "id" bigserial PRIMARY KEY, "user_id" bigint NOT NULL, "kind" varchar(8) NOT NULL,
        "next_run_at" timestamptz NOT NULL, "last_period_key" varchar(16), "lease_expires_at" timestamptz,
        "created_at" timestamptz NOT NULL DEFAULT now(), "updated_at" timestamptz NOT NULL DEFAULT now(),
        CONSTRAINT "fk_summary_schedules_user" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE,
        CONSTRAINT "uq_summary_schedules_kind" UNIQUE ("user_id","kind"),
        CONSTRAINT "ck_summary_schedules_kind" CHECK ("kind" IN ('week','cycle'))
      )`)
    await queryRunner.query(
      `CREATE INDEX "idx_summary_schedules_due" ON "summary_schedules" ("next_run_at")`,
    )
  }

  async down(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`DROP TABLE "summary_schedules"`)
  }
}
