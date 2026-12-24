import { CanActivate, type ExecutionContext, INestApplication } from '@nestjs/common'
import { Test } from '@nestjs/testing'
import { randomUUID } from 'node:crypto'
import request from 'supertest'
import { App } from 'supertest/types'
import { DataSource } from 'typeorm'
import { AppModule } from '../src/app.module'
import { configureApplication } from '../src/configure-application'
import { JwtAuthGuard } from '../src/modules/auth/guards/jwt-auth.guard'

// Runs against a real PostgreSQL with migrations applied (see apps/server/README.md):
// E2E_DATABASE=true DATABASE_PORT=6719 ... pnpm --filter @billet/server test:e2e
const describeWithDatabase = process.env.E2E_DATABASE === 'true' ? describe : describe.skip

jest.setTimeout(30_000)

/** Authenticates as the user id in the `x-test-user` header. */
class HeaderAuthGuard implements CanActivate {
  canActivate(context: ExecutionContext): boolean {
    const req = context.switchToHttp().getRequest()
    req.user = { id: String(req.headers['x-test-user']), email: 'e2e@example.com' }
    return true
  }
}

type Expense = { id: string; version: number; categoryId: string }
type ListBody = {
  data: Expense[]
  nextCursor: string | null
  totals: { currency: string; totalMinor: string; count: number }[]
}

describeWithDatabase('Expense search and filters (e2e, database)', () => {
  let app: INestApplication<App>
  let dataSource: DataSource
  let userA: string
  let userB: string
  let pho: Expense
  let coffee: Expense
  let parking: Expense

  beforeAll(async () => {
    const module = await Test.createTestingModule({ imports: [AppModule] })
      .overrideGuard(JwtAuthGuard)
      .useClass(HeaderAuthGuard)
      .compile()
    app = module.createNestApplication()
    configureApplication(app)
    await app.init()
    dataSource = app.get(DataSource)
    userA = await createUser()
    userB = await createUser()
    const [food, transport] = await dataSource.query<{ id: string }[]>(
      `SELECT id::text AS id FROM categories WHERE user_id IS NULL AND active ORDER BY sort_order LIMIT 2`,
    )
    pho = await create(userA, {
      amountMinor: '55000',
      caption: 'Phở bò tái',
      merchant: 'Phở Thìn',
      location: 'Lò Đúc, Hà Nội',
      latitude: '21.017264',
      longitude: '105.856133',
      categoryId: food.id,
      occurredAt: '2026-12-10T05:00:00.000Z',
    })
    coffee = await create(userA, {
      amountMinor: '45000',
      caption: 'Cà phê sáng',
      merchant: 'Cà phê Mộc',
      categoryId: food.id,
      occurredAt: '2026-12-11T01:00:00.000Z',
    })
    parking = await create(userA, {
      amountMinor: '5000',
      caption: 'Gửi xe',
      categoryId: transport.id,
      occurredAt: '2026-12-12T01:00:00.000Z',
    })
    await create(userB, {
      amountMinor: '60000',
      caption: 'Phở gà',
      merchant: 'Phở Thìn',
      latitude: '21.017264',
      longitude: '105.856133',
      categoryId: food.id,
      occurredAt: '2026-12-10T05:00:00.000Z',
    })
  })

  afterAll(async () => {
    if (dataSource) await dataSource.query('DELETE FROM users WHERE id = ANY($1)', [[userA, userB]])
    await app?.close()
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

  async function create(user: string, fields: Record<string, string>): Promise<Expense> {
    const response = await request(app.getHttpServer())
      .post('/api/v1/expenses')
      .set('x-test-user', user)
      .send({
        currency: 'VND',
        occurredTimezone: 'Asia/Ho_Chi_Minh',
        idempotencyKey: randomUUID(),
        ...fields,
      })
      .expect(201)
    return response.body as Expense
  }

  async function list(user: string, query: string): Promise<ListBody> {
    const response = await request(app.getHttpServer())
      .get(`/api/v1/expenses?currency=VND&${query}`)
      .set('x-test-user', user)
      .expect(200)
    return response.body as ListBody
  }

  const ids = (body: ListBody) => body.data.map((row) => row.id)

  it('finds "Phở" by typing "pho" and only in the own account', async () => {
    const body = await list(userA, 'q=pho')
    expect(ids(body)).toEqual([pho.id])
    expect(body.totals).toEqual([{ currency: 'VND', totalMinor: '55000', count: 1 }])
  })

  it('requires every word and searches the location too', async () => {
    expect(ids(await list(userA, `q=${encodeURIComponent('hà nội phở')}`))).toEqual([pho.id])
    expect(ids(await list(userA, 'q=pho%20xe'))).toEqual([])
  })

  it('returns only totals with limit=0', async () => {
    const body = await list(userA, 'q=ca%20phe&limit=0')
    expect(body).toEqual({
      data: [],
      nextCursor: null,
      totals: [{ currency: 'VND', totalMinor: '45000', count: 1 }],
    })
  })

  it('combines categories, amount range and photo filters', async () => {
    const both = await list(
      userA,
      `categoryId=${pho.categoryId}&categoryId=${parking.categoryId}&minAmountMinor=5000&maxAmountMinor=50000`,
    )
    expect(ids(both)).toEqual([parking.id, coffee.id])
    expect(both.totals).toEqual([{ currency: 'VND', totalMinor: '50000', count: 2 }])
    expect(ids(await list(userA, 'hasMedia=true'))).toEqual([])
    expect(ids(await list(userA, 'hasMedia=false'))).toHaveLength(3)
  })

  it('filters by a place typed without a learning key', async () => {
    expect(ids(await list(userA, `merchantKey=${encodeURIComponent('ca phe moc')}`))).toEqual([
      coffee.id,
    ])
  })

  it('keeps cursor pages stable under a filter', async () => {
    const first = await list(userA, 'categoryId=' + pho.categoryId + '&limit=1')
    expect(ids(first)).toEqual([coffee.id])
    const second = await list(
      userA,
      `categoryId=${pho.categoryId}&limit=1&cursor=${encodeURIComponent(first.nextCursor ?? '')}`,
    )
    expect(ids(second)).toEqual([pho.id])
    expect(second.nextCursor).toBeNull()
  })

  it('updates the search key when an expense is edited', async () => {
    await request(app.getHttpServer())
      .patch(`/api/v1/expenses/${parking.id}`)
      .set('x-test-user', userA)
      .send({ version: parking.version, caption: 'Vé gửi xe máy Bến Thành' })
      .expect(200)
    expect(ids(await list(userA, 'q=ben%20thanh'))).toEqual([parking.id])
    expect(ids(await list(userA, 'q=gui%20xe'))).toEqual([parking.id])
  })

  it('lists frequent places of the own account', async () => {
    const response = await request(app.getHttpServer())
      .get('/api/v1/expenses/places?currency=VND')
      .set('x-test-user', userA)
      .expect(200)
    expect(response.body).toEqual([
      {
        merchantKey: 'ca phe moc',
        merchant: 'Cà phê Mộc',
        count: 1,
        totalMinor: '45000',
        lastOccurredAt: '2026-12-11T01:00:00.000Z',
      },
      {
        merchantKey: 'pho thin',
        merchant: 'Phở Thìn',
        count: 1,
        totalMinor: '55000',
        lastOccurredAt: '2026-12-10T05:00:00.000Z',
      },
    ])
  })

  it('maps only the own expenses saved with coordinates in the range', async () => {
    const response = await request(app.getHttpServer())
      .get(
        '/api/v1/expenses/map?currency=VND&from=2026-11-30T17:00:00.000Z&to=2026-12-31T17:00:00.000Z',
      )
      .set('x-test-user', userA)
      .expect(200)
    // A place name alone (the coffee and parking expenses) never becomes a point (BR-21).
    expect(response.body).toEqual({
      points: [
        {
          id: pho.id,
          latitude: '21.017264',
          longitude: '105.856133',
          amountMinor: '55000',
          mediaAssetId: null,
          categoryId: pho.categoryId,
          merchant: 'Phở Thìn',
          occurredAt: '2026-12-10T05:00:00.000Z',
        },
      ],
      truncated: false,
    })

    const outside = await request(app.getHttpServer())
      .get(
        '/api/v1/expenses/map?currency=VND&from=2026-10-31T17:00:00.000Z&to=2026-11-30T17:00:00.000Z',
      )
      .set('x-test-user', userA)
      .expect(200)
    expect(outside.body).toEqual({ points: [], truncated: false })

    await request(app.getHttpServer())
      .get('/api/v1/expenses/map?currency=VND')
      .set('x-test-user', userA)
      .expect(400)
  })

  it('rejects invalid filters', async () => {
    for (const query of [
      'minAmountMinor=10&maxAmountMinor=1',
      'hasMedia=yes',
      'categoryId=0',
      'limit=-1',
      `q=${'a'.repeat(101)}`,
    ])
      await request(app.getHttpServer())
        .get(`/api/v1/expenses?${query}`)
        .set('x-test-user', userA)
        .expect(400)
  })
})
