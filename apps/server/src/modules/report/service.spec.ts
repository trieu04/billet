import { BadRequestException } from '@nestjs/common'
import type { DataSource } from 'typeorm'
import type { ReportQueryDto } from './dto'
import { ReportService } from './service'

function setup() {
  const db = { query: jest.fn().mockResolvedValue([]) }
  return { db, service: new ReportService(db as unknown as DataSource) }
}

const base: ReportQueryDto = {
  from: '2026-11-26T17:00:00.000Z',
  to: '2026-12-26T17:00:00.000Z',
  currency: 'VND',
  timezone: 'Asia/Ho_Chi_Minh',
  granularity: 'day',
}

describe('ReportService comparison range', () => {
  it('compares with the range of the same length just before by default', async () => {
    const { service } = setup()
    const report = await service.get('1', base)
    expect(report.comparison).toMatchObject({
      from: '2026-10-27T17:00:00.000Z',
      to: '2026-11-26T17:00:00.000Z',
    })
  })

  it('compares with the supplied previous cycle', async () => {
    const { service, db } = setup()
    const report = await service.get('1', {
      ...base,
      compareFrom: '2026-10-26T17:00:00.000Z',
      compareTo: '2026-11-26T17:00:00.000Z',
    })
    expect(report.comparison).toMatchObject({
      from: '2026-10-26T17:00:00.000Z',
      to: '2026-11-26T17:00:00.000Z',
    })
    expect(db.query).toHaveBeenCalledWith(expect.any(String), [
      '1',
      'VND',
      new Date('2026-10-26T17:00:00.000Z'),
      new Date('2026-11-26T17:00:00.000Z'),
    ])
  })

  it.each([
    [{ compareFrom: '2026-10-26T17:00:00.000Z' }],
    [{ compareTo: '2026-11-26T17:00:00.000Z' }],
    [{ compareFrom: '2026-11-26T17:00:00.000Z', compareTo: '2026-10-26T17:00:00.000Z' }],
    [{ compareFrom: '2024-01-01T00:00:00.000Z', compareTo: '2026-01-01T00:00:00.000Z' }],
  ])('rejects an incomplete or invalid comparison range %j', async (comparison) => {
    const { service, db } = setup()
    await expect(service.get('1', { ...base, ...comparison })).rejects.toBeInstanceOf(
      BadRequestException,
    )
    expect(db.query).not.toHaveBeenCalled()
  })
})
