import {
  CanActivate,
  type ExecutionContext,
  INestApplication,
  ValidationPipe,
} from '@nestjs/common'
import { Test } from '@nestjs/testing'
import { DocumentBuilder, SwaggerModule } from '@nestjs/swagger'
import request from 'supertest'
import { App } from 'supertest/types'
import { JwtAuthGuard } from '../src/modules/auth/guards/jwt-auth.guard'
import { BudgetController } from '../src/modules/budget/controller'
import { BudgetService } from '../src/modules/budget/service'

class TestAuthGuard implements CanActivate {
  canActivate(context: ExecutionContext): boolean {
    context.switchToHttp().getRequest().user = { id: '101', email: 'devt@example.com' }
    return true
  }
}

describe('Budgets (e2e)', () => {
  let app: INestApplication<App>
  const overview = { month: '2026-12', currency: 'VND', isSet: false }
  const budgets = {
    overview: jest.fn().mockResolvedValue(overview),
    set: jest.fn().mockResolvedValue(overview),
    clear: jest.fn().mockResolvedValue(overview),
  }

  beforeAll(async () => {
    const module = await Test.createTestingModule({
      controllers: [BudgetController],
      providers: [JwtAuthGuard, { provide: BudgetService, useValue: budgets }],
    })
      .overrideGuard(JwtAuthGuard)
      .useClass(TestAuthGuard)
      .compile()
    app = module.createNestApplication()
    app.setGlobalPrefix('api/v1')
    app.useGlobalPipes(new ValidationPipe({ whitelist: true, transform: true }))
    await app.init()
  })

  beforeEach(() => jest.clearAllMocks())
  afterAll(async () => app.close())

  it('returns the cycle in progress when no cycle key is supplied', async () => {
    await request(app.getHttpServer()).get('/api/v1/budgets?currency=VND').expect(200, overview)
    expect(budgets.overview).toHaveBeenCalledWith('101', undefined, 'VND')
  })

  it('returns the requested cycle of the authenticated account', async () => {
    await request(app.getHttpServer()).get('/api/v1/budgets?month=2027-01&currency=VND').expect(200)
    expect(budgets.overview).toHaveBeenCalledWith('101', '2027-01', 'VND')
  })

  it('sets a recurring limit from a cycle', async () => {
    await request(app.getHttpServer())
      .put('/api/v1/budgets')
      .send({ month: '2026-12', currency: 'VND', limitMinor: '5000000' })
      .expect(200)
    expect(budgets.set).toHaveBeenCalledWith('101', '2026-12', 'VND', '5000000')
  })

  it('removes the limit from a cycle on', async () => {
    await request(app.getHttpServer())
      .delete('/api/v1/budgets?month=2027-01&currency=VND')
      .expect(200, overview)
    expect(budgets.clear).toHaveBeenCalledWith('101', '2027-01', 'VND')
  })

  it.each([
    ['get', '/api/v1/budgets?month=2026-13&currency=VND'],
    ['get', '/api/v1/budgets?month=2026-12'],
    ['delete', '/api/v1/budgets?currency=VND'],
    ['delete', '/api/v1/budgets?month=2026-12&currency=vnd'],
  ] as const)('rejects %s %s', async (method, path) => {
    await request(app.getHttpServer())[method](path).expect(400)
    expect(budgets.overview).not.toHaveBeenCalled()
    expect(budgets.clear).not.toHaveBeenCalled()
  })

  it.each([{ limitMinor: '0' }, { limitMinor: '-1' }, { limitMinor: 5000 }, {}])(
    'rejects an invalid limit %j',
    async (limit) => {
      await request(app.getHttpServer())
        .put('/api/v1/budgets')
        .send({ month: '2026-12', currency: 'VND', ...limit })
        .expect(400)
      expect(budgets.set).not.toHaveBeenCalled()
    },
  )

  it('documents the overview response for every budget operation', () => {
    const document = SwaggerModule.createDocument(app, new DocumentBuilder().build())
    const path = document.paths['/api/v1/budgets']
    for (const operation of [path?.get, path?.put, path?.delete])
      expect(operation?.responses?.['200']).toMatchObject({
        content: {
          'application/json': {
            schema: { $ref: expect.stringContaining('BudgetOverviewResponseDto') },
          },
        },
      })
    expect(document.components?.schemas?.BudgetTodayDto).toMatchObject({
      properties: { state: { enum: ['within', 'near', 'over'], nullable: true } },
    })
  })
})
