import { describe, expect, it } from 'vitest'

import { permissionPrimerContent, type PrimerPermission } from './permission-primer-content'

const PERMISSIONS: PrimerPermission[] = ['camera', 'location', 'notifications']

describe('permissionPrimerContent', () => {
  it.each(PERMISSIONS)('asks for %s with a purpose and where the data goes', (permission) => {
    const content = permissionPrimerContent(permission, 'undetermined', 'ios')

    expect(content.title).not.toBe('')
    expect(content.purpose).not.toBe('')
    expect(content.dataNote).not.toBe('')
    expect(content.allowLabel).toMatch(/^Cho phép /)
    expect(content.laterLabel).toBe('Để sau')
    expect(content.deniedNote).toBeUndefined()
  })

  it('uses the data notes from the design', () => {
    expect(permissionPrimerContent('camera', 'undetermined', 'ios').dataNote).toBe(
      'Ảnh chỉ được lưu khi bạn bấm Lưu.',
    )
    expect(permissionPrimerContent('notifications', 'undetermined', 'android').dataNote).toBe(
      'Billet chỉ gửi những thông báo bạn đã bật.',
    )
    expect(permissionPrimerContent('location', 'undetermined', 'ios').dataNote).toContain(
      'Tắt được trong Cài đặt',
    )
  })

  it.each(['ios', 'android'])('sends a denied permission to Settings on %s', (platform) => {
    const content = permissionPrimerContent('location', 'denied', platform)

    expect(content.allowLabel).toBe('Mở Cài đặt')
    expect(content.deniedNote).toBe('Quyền vị trí đang tắt. Bật lại trong Cài đặt của điện thoại.')
  })

  it('lets the browser ask again on web', () => {
    const content = permissionPrimerContent('camera', 'denied', 'web')

    expect(content.allowLabel).toBe('Thử lại')
    expect(content.deniedNote).toContain('Trình duyệt đang chặn quyền camera')
  })
})
