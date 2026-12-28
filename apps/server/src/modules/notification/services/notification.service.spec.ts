import { NotFoundException } from '@nestjs/common'
import type { Repository } from 'typeorm'
import type { RealtimeService } from '../../realtime/services/realtime.service'
import type { NotificationEntity } from '../entities/notification.entity'
import { NotificationsService } from './notification.service'
import type { PushNotificationsService } from './push.service'

describe('NotificationsService', () => {
  const repository = {
    create: jest.fn(),
    save: jest.fn(),
    findAndCount: jest.fn(),
    countBy: jest.fn(),
    findOneBy: jest.fn(),
    update: jest.fn(),
    softDelete: jest.fn(),
  }
  const realtime = { publish: jest.fn() }
  const service = new NotificationsService(
    repository as unknown as Repository<NotificationEntity>,
    realtime as unknown as RealtimeService,
  )

  beforeEach(() => jest.clearAllMocks())

  it('always scopes list queries to the current user', async () => {
    repository.findAndCount.mockResolvedValue([[], 0])

    await expect(service.list('1', 2, 10)).resolves.toEqual({
      data: [],
      page: 2,
      limit: 10,
      total: 0,
    })
    expect(repository.findAndCount).toHaveBeenCalledWith(
      expect.objectContaining({ where: { userId: '1' }, skip: 10, take: 10 }),
    )
  })

  it('publishes only an identifier after creating a notification', async () => {
    const createdAt = new Date('2026-10-14T00:00:00.000Z')
    const entity = {
      id: '42',
      userId: '1',
      type: 'expense.processed',
      title: 'Receipt processed',
      body: 'Ready to review',
      metadata: { expenseId: 'expense-1' },
      readAt: null,
      createdAt,
    }
    repository.create.mockReturnValue(entity)
    repository.save.mockResolvedValue(entity)

    await service.create({
      userId: entity.userId,
      type: entity.type,
      title: entity.title,
      body: entity.body,
      metadata: entity.metadata,
    })

    expect(realtime.publish).toHaveBeenCalledWith('1', 'notification.created', {
      notificationId: '42',
    })
  })

  it('does not update a notification owned by another user', async () => {
    repository.findOneBy.mockResolvedValue(null)

    await expect(service.markRead('1', '42')).rejects.toBeInstanceOf(NotFoundException)
    expect(repository.findOneBy).toHaveBeenCalledWith({
      id: '42',
      userId: '1',
    })
    expect(repository.update).not.toHaveBeenCalled()
  })

  it('soft deletes only a notification owned by the current user', async () => {
    repository.softDelete.mockResolvedValue({ affected: 1 })

    await expect(service.remove('1', '42')).resolves.toBeUndefined()

    expect(repository.softDelete).toHaveBeenCalledWith({
      id: '42',
      userId: '1',
    })
    expect(realtime.publish).toHaveBeenCalledWith('1', 'notification.deleted', {
      notificationId: '42',
    })
  })

  it('sends the route, type and category with the push and keeps the route in metadata', async () => {
    const push = { sendToUser: jest.fn() }
    const withPush = new NotificationsService(
      repository as unknown as Repository<NotificationEntity>,
      realtime as unknown as RealtimeService,
      push as unknown as PushNotificationsService,
    )
    repository.findOneBy.mockResolvedValue(null)
    repository.create.mockImplementation((value: object) => ({
      id: '9',
      createdAt: new Date(),
      ...value,
    }))
    repository.save.mockImplementation((value: object) => Promise.resolve(value))

    await withPush.create({
      userId: '1',
      type: 'journal.reminder',
      title: 'Ghi lại hôm nay',
      body: 'Bạn có khoản chi nào muốn lưu vào Billet không?',
      metadata: { localDate: '2026-12-17' },
      deduplicationKey: 'journal-reminder:2026-12-17',
      route: '/capture',
      category: 'journal-reminder',
    })

    expect(repository.create).toHaveBeenCalledWith(
      expect.not.objectContaining({ route: expect.anything(), category: expect.anything() }),
    )
    expect(repository.create).toHaveBeenCalledWith(
      expect.objectContaining({ metadata: { localDate: '2026-12-17', route: '/capture' } }),
    )
    expect(push.sendToUser).toHaveBeenCalledWith('1', {
      title: 'Ghi lại hôm nay',
      body: 'Bạn có khoản chi nào muốn lưu vào Billet không?',
      data: {
        notificationId: '9',
        type: 'journal.reminder',
        metadata: JSON.stringify({ localDate: '2026-12-17', route: '/capture' }),
        route: '/capture',
      },
      category: 'journal-reminder',
    })
  })
})
