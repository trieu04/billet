export type PrimerPermission = 'camera' | 'location' | 'notifications'
export type PrimerStatus = 'undetermined' | 'denied'
export type PrimerIcon = 'camera' | 'map-pin' | 'bell'

export type PermissionPrimerContent = {
  icon: PrimerIcon
  title: string
  purpose: string
  dataNote: string
  /** Present only when the system has blocked the prompt and the user must use Settings. */
  deniedNote?: string
  allowLabel: string
  laterLabel: string
}

const BASE: Record<
  PrimerPermission,
  Omit<PermissionPrimerContent, 'deniedNote' | 'laterLabel'> & { name: string }
> = {
  camera: {
    name: 'camera',
    icon: 'camera',
    title: 'Chụp khoản chi ngay lúc trả tiền',
    purpose: 'Billet dùng camera để chụp món, hoá đơn hay nơi bạn vừa chi.',
    dataNote: 'Ảnh chỉ được lưu khi bạn bấm Lưu.',
    allowLabel: 'Cho phép camera',
  },
  location: {
    name: 'vị trí',
    icon: 'map-pin',
    title: 'Nhớ khoản chi bằng nơi bạn đứng',
    purpose: 'Billet gắn vị trí khi bạn chọn, để bạn xem lại khoản chi theo nơi chốn.',
    dataNote:
      'Toạ độ được lưu cùng khoản chi; tên chỗ do điện thoại tra cứu. Tắt được trong Cài đặt.',
    allowLabel: 'Cho phép vị trí',
  },
  notifications: {
    name: 'thông báo',
    icon: 'bell',
    title: 'Không bỏ sót khoản chi nào',
    purpose: 'Billet nhắc bạn ghi chép, báo khi chi tiêu chạm hạn mức và gửi tóm tắt tuần, tháng.',
    dataNote: 'Billet chỉ gửi những thông báo bạn đã bật.',
    allowLabel: 'Cho phép thông báo',
  },
}

/**
 * Copy for the shared permission primer. A denied permission can only be changed in the
 * system Settings app, except on web where the browser may ask again.
 */
export function permissionPrimerContent(
  permission: PrimerPermission,
  status: PrimerStatus,
  platform: 'ios' | 'android' | 'web' | (string & {}),
): PermissionPrimerContent {
  const { name, ...content } = BASE[permission]
  if (status === 'undetermined') return { ...content, laterLabel: 'Để sau' }

  return {
    ...content,
    deniedNote:
      platform === 'web'
        ? `Trình duyệt đang chặn quyền ${name}. Cho phép trong cài đặt trang rồi thử lại.`
        : `Quyền ${name} đang tắt. Bật lại trong Cài đặt của điện thoại.`,
    allowLabel: platform === 'web' ? 'Thử lại' : 'Mở Cài đặt',
    laterLabel: 'Để sau',
  }
}
