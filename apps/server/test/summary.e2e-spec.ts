import { CanActivate, type ExecutionContext, INestApplication } from '@nestjs/common'
import { Test } from '@nestjs/testing'
import { randomUUID } from 'node:crypto'
import request from 'supertest'
import { App } from 'supertest/types'
import { DataSource } from 'typeorm'
import { AppModule } from '../src/app.module'
import { configureApplication } from '../src/configure-application'
import { JwtAuthGuard } from '../src/modules/auth/guards/jwt-auth.guard'
import { SummaryService } from '../src/modules/summary/service'

// Runs against a real PostgreSQL with migrations applied (see apps/server/README.md).
const describeWithDatabase = process.env.E2E_DATABASE === 'true' ? describe : describe.skip

jest.setTimeout(30_000)

class HeaderAuthGuard implements CanActivate {
  canActivate(context: ExecutionContext): boolean {
    const req = context.switchToHttp().getRequest()
    req.user = { id: String(req.headers['x-test-user']), email: 'e2e@example.com' }
    return true
  }
}

type Row = { kind: string; nextRunAt: string; lastPeriodKey: string | null }

describeWithDatabase('Weekly and cycle summaries (e2e, database)', () => {
  let app: INestApplication<App>
  let dataSource: DataSource
  let summaries: SummaryService
  let active: string
  let quiet: string
  let off: string
  let food: { id: string; name: string }

  beforeAll(async () => {
    const module = await Test.createTestingModule({ imports: [AppModule] })
      .overrideGuard(JwtAuthGuard)
      .useClass(HeaderAuthGuard)
      .compile()
    app = module.createNestApplication()
    configureApplication(app)
    await app.init()
    dataSource = app.get(DataSource)
    summaries = app.get(SummaryService)
    ;[food] = await dataSource.query<{ id: string; name: string }[]>(
      `SELECT id::text AS id, name FROM categories WHERE user_id IS NULL AND active ORDER BY sort_order LIMIT 1`,
    )
    active = await createUser()
    quiet = await createUser()
    off = await createUser()
    for (const user of [active, quiet]) await settings(user, { summaryEnabled: true })
    await settings(off, { summaryEnabled: false })
    // Week of 14–20 Dec 2026: 75.000₫; the week before: 100.000₫.
    await expense(active, '55000', '2026-12-15T05:00:00.000Z', food.id)
    await expense(active, '20000', '2026-12-20T16:00:00.000Z', food.id)
    await expense(active, '100000', '2026-12-09T05:00:00.000Z', food.id)
    // 20.000₫ above is Sunday 23:00 local and counts; Monday 00:30 local belongs to the next week.
    await expense(active, '999000', '2026-12-20T17:30:00.000Z', food.id)
  })

  afterAll(async () => {
    await app?.close()
  })

  it('exposes the new settings and keeps fields a partial update leaves out', async () => {
    await settings(active, { reminderEnabled: true, reminderTime: '21:30' })
    const response = await request(app.getHttpServer())
      .patch('/api/v1/profile/settings')
      .set('x-test-user', active)
      .send({ notificationAmountsHidden: false })
      .expect(200)
    expect(response.body).toMatchObject({
      summaryEnabled: true,
      notificationAmountsHidden: false,
      reminderEnabled: true,
      reminderTime: '21:30',
    })
  })

  it('records the onboarding marks on the server clock and clears them on false', async () => {
    // A client-supplied time is stripped by the whitelist; the server records its own.
    const marked = await request(app.getHttpServer())
      .patch('/api/v1/profile/settings')
      .set('x-test-user', active)
      .send({ introCompleted: true, checklistDismissed: true, introCompletedAt: '2000-01-01' })
      .expect(200)
    expect(Date.parse(marked.body.introCompletedAt)).toBeGreaterThan(Date.parse('2026-01-01'))
    expect(marked.body.checklistDismissedAt).toEqual(expect.any(String))

    const cleared = await request(app.getHttpServer())
      .patch('/api/v1/profile/settings')
      .set('x-test-user', active)
      .send({ checklistDismissed: false })
      .expect(200)
    expect(cleared.body).toMatchObject({
      checklistDismissedAt: null,
      introCompletedAt: marked.body.introCompletedAt,
    })
  })

  it('creates week and cycle schedules for users who turned summaries on', async () => {
    await summaries.runDue(new Date('2026-12-18T00:00:00Z'))
    expect(await schedules(active)).toEqual([
      { kind: 'cycle', nextRunAt: '2027-01-01T02:00:00.000Z', lastPeriodKey: null },
      { kind: 'week', nextRunAt: '2026-12-21T02:00:00.000Z', lastPeriodKey: null },
    ])
    expect(await schedules(quiet)).toHaveLength(2)
    expect(await schedules(off)).toEqual([])
  })

  it('sends last week once, and nothing for a week without expenses', async () => {
    const monday = new Date('2026-12-21T02:00:30Z')
    await Promise.all([summaries.runDue(monday), summaries.runDue(monday)])
    await summaries.runDue(monday)
    const sent = await notifications(active)
    expect(sent).toEqual([
      {
        type: 'summary.week',
        title: 'Tuần 14/12 – 20/12',
        body: `Đã chi 75.000₫ · 2 khoảnh khắc · nhiều nhất cho ${food.name} · ít hơn tuần trước 25%`,
        deduplicationKey: 'summary:week:2026-W51',
        route: '/statistics?period=week&date=2026-12-14',
      },
    ])
    expect(await notifications(quiet)).toEqual([])
    expect(await schedules(active)).toContainEqual({
      kind: 'week',
      nextRunAt: '2026-12-28T02:00:00.000Z',
      lastPeriodKey: '2026-W51',
    })
  })

  it('moves future runs when the cycle start day changes', async () => {
    await settings(active, { budgetCycleStartDay: 25 })
    await summaries.runDue(new Date('2026-12-21T03:00:00Z'))
    expect(await schedules(active)).toContainEqual({
      kind: 'cycle',
      nextRunAt: '2026-12-25T02:00:00.000Z',
      lastPeriodKey: null,
    })
  })

  it('drops schedules when summaries are turned off', async () => {
    await settings(active, { summaryEnabled: false })
    await summaries.runDue(new Date('2026-12-21T03:01:00Z'))
    expect(await schedules(active)).toEqual([])
    expect(await schedules(quiet)).toHaveLength(2)
  })

  async function createUser(): Promise<string> {
    const name = `e2e${randomUUID().slice(0, 8)}`
    const rows = await dataSource.query<{ id: string }[]>(
      `INSERT INTO users (username, email, display_name, password_hash)
       VALUES ($1, $2, $1, 'x') RETURNING id::text AS id`,
      [name, `${name}@example.com`],
    )
    return rows[0].id
  }

  async function settings(user: string, body: Record<string, unknown>) {
    await request(app.getHttpServer())
      .patch('/api/v1/profile/settings')
      .set('x-test-user', user)
      .send(body)
      .expect(200)
  }

  async function expense(
    user: string,
    amountMinor: string,
    occurredAt: string,
    categoryId: string,
  ) {
    await request(app.getHttpServer())
      .post('/api/v1/expenses')
      .set('x-test-user', user)
      .send({
        amountMinor,
        currency: 'VND',
        occurredAt,
        occurredTimezone: 'Asia/Ho_Chi_Minh',
        categoryId,
        idempotencyKey: randomUUID(),
      })
      .expect(201)
  }

  async function schedules(user: string): Promise<Row[]> {
    const rows = await dataSource.query<{ kind: string; next: Date; key: string | null }[]>(
      `SELECT kind, next_run_at AS next, last_period_key AS key FROM summary_schedules
        WHERE user_id = $1 ORDER BY kind`,
      [user],
    )
    return rows.map((row) => ({
      kind: row.kind,
      nextRunAt: row.next.toISOString(),
      lastPeriodKey: row.key,
    }))
  }

  async function notifications(user: string) {
    return dataSource.query<Record<string, string>[]>(
      `SELECT type, title, body, deduplication_key AS "deduplicationKey", metadata->>'route' AS route
         FROM notifications WHERE user_id = $1 AND type LIKE 'summary.%' ORDER BY id`,
      [user],
    )
  }
})
