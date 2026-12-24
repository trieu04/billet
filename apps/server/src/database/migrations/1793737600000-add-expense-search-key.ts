import type { MigrationInterface, QueryRunner } from 'typeorm'

const BATCH_SIZE = 1000
const MAX_LENGTH = 900

// Frozen copy of the normalizer at the time of this migration, so later changes to the app
// code do not change what this backfill writes.
function normalize(value: string): string {
  return value
    .normalize('NFD')
    .replace(/\p{M}+/gu, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
}

type Row = { id: string; caption: string | null; merchant: string | null; location: string | null }

export class AddExpenseSearchKey1793737600000 implements MigrationInterface {
  name = 'AddExpenseSearchKey1793737600000'

  async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`ALTER TABLE "expenses" ADD COLUMN "search_key" varchar(${MAX_LENGTH})`)
    let lastId = '0'
    for (;;) {
      const rows: Row[] = await queryRunner.query(
        // Order by the bigint column, not the text alias, so batches follow `e.id > $1`.
        `SELECT e.id::text AS id, e.caption, e.merchant, e.location FROM "expenses" e
         WHERE e.id > $1 ORDER BY e.id LIMIT ${BATCH_SIZE}`,
        [lastId],
      )
      if (rows.length === 0) break
      const keys = rows.map((row) => {
        const key = [row.caption, row.merchant, row.location]
          .map((value) => (value ? normalize(value) : ''))
          .filter(Boolean)
          .join(' ')
          .slice(0, MAX_LENGTH)
          .trim()
        return key || null
      })
      await queryRunner.query(
        `UPDATE "expenses" AS e SET "search_key" = v.key
         FROM unnest($1::bigint[], $2::varchar[]) AS v(id, key) WHERE e.id = v.id`,
        [rows.map((row) => row.id), keys],
      )
      lastId = rows[rows.length - 1].id
    }
  }

  async down(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`ALTER TABLE "expenses" DROP COLUMN "search_key"`)
  }
}
