import type { MigrationInterface, QueryRunner } from 'typeorm'

export class AddCategoryBudgets1793651200000 implements MigrationInterface {
  name = 'AddCategoryBudgets1793651200000'

  async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`
      CREATE TABLE "category_budgets" (
        "id" bigserial PRIMARY KEY, "user_id" bigint NOT NULL, "category_id" bigint NOT NULL,
        "currency" varchar(3) NOT NULL, "effective_month" date NOT NULL, "limit_minor" bigint,
        "created_at" timestamptz NOT NULL DEFAULT now(), "updated_at" timestamptz NOT NULL DEFAULT now(),
        CONSTRAINT "fk_category_budgets_user" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE,
        CONSTRAINT "fk_category_budgets_category" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE CASCADE,
        CONSTRAINT "uq_category_budgets_month" UNIQUE ("user_id","category_id","currency","effective_month"),
        CONSTRAINT "ck_category_budgets_limit" CHECK ("limit_minor" IS NULL OR "limit_minor" > 0)
      )`)
    await queryRunner.query(
      `CREATE INDEX "idx_category_budgets_category" ON "category_budgets" ("category_id")`,
    )
  }

  async down(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`DROP TABLE "category_budgets"`)
  }
}
