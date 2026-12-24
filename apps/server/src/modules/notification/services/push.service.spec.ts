import type { Repository } from 'typeorm'
import { PushDeviceEntity, PushPlatform } from '../entities/push-device.entity'
import { PushNotificationsService } from './push.service'

describe('PushNotificationsService', () => {
  const devices = {
    findOneBy: jest.fn(),
    create: jest.fn((value) => value),
    save: jest.fn((value) => Promise.resolve({ id: '7', ...value })),
    update: jest.fn(),
  }
  const service = new PushNotificationsService(devices as unknown as Repository<PushDeviceEntity>, {
    enabled: false,
    serviceAccountFile: '',
  })

  beforeEach(() => jest.clearAllMocks())

  it('registers a normalized token for the current user', async () => {
    devices.findOneBy.mockResolvedValue(null)
    await expect(service.register('1', ' token ', PushPlatform.Android)).resolves.toEqual({
      id: '7',
      platform: PushPlatform.Android,
      active: true,
    })
    expect(devices.findOneBy).toHaveBeenCalledWith({ token: 'token' })
  })

  it('only deactivates a token owned by the current user', async () => {
    await service.unregister('1', ' token ')
    expect(devices.update).toHaveBeenCalledWith(
      { userId: '1', token: 'token', active: true },
      { active: false },
    )
  })

  it('sends to the app channel and adds the iOS category for action buttons', async () => {
    const sendEachForMulticast = jest.fn().mockResolvedValue({
      responses: [
        { success: true },
        { success: false, error: { code: 'messaging/registration-token-not-registered' } },
      ],
    })
    const active = {
      ...devices,
      findBy: jest.fn().mockResolvedValue([
        { id: '1', token: 'a' },
        { id: '2', token: 'b' },
      ]),
    }
    const sender = new PushNotificationsService(active as unknown as Repository<PushDeviceEntity>, {
      enabled: false,
      serviceAccountFile: '',
    })
    Object.assign(sender, { messaging: { sendEachForMulticast } })

    await sender.sendToUser('1', {
      title: 'Ghi lại hôm nay',
      body: 'Chụp một khoảnh khắc nhé',
      data: { type: 'journal.reminder', route: '/capture' },
      category: 'journal-reminder',
    })

    expect(active.findBy).toHaveBeenCalledWith({ userId: '1', active: true })
    expect(sendEachForMulticast).toHaveBeenCalledWith({
      tokens: ['a', 'b'],
      notification: { title: 'Ghi lại hôm nay', body: 'Chụp một khoảnh khắc nhé' },
      data: { type: 'journal.reminder', route: '/capture' },
      android: { priority: 'high', notification: { channelId: 'default' } },
      apns: { payload: { aps: { category: 'journal-reminder' } } },
    })
    expect(active.update).toHaveBeenCalledWith({ id: expect.anything() }, { active: false })
  })

  it('omits the iOS category when the message has none', async () => {
    const sendEachForMulticast = jest.fn().mockResolvedValue({ responses: [{ success: true }] })
    const active = { ...devices, findBy: jest.fn().mockResolvedValue([{ id: '1', token: 'a' }]) }
    const sender = new PushNotificationsService(active as unknown as Repository<PushDeviceEntity>, {
      enabled: false,
      serviceAccountFile: '',
    })
    Object.assign(sender, { messaging: { sendEachForMulticast } })

    await sender.sendToUser('1', { title: 't', body: 'b' })

    expect(sendEachForMulticast.mock.calls[0]?.[0]).not.toHaveProperty('apns')
  })
})
