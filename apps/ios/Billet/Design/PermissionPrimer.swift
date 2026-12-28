import SwiftUI
import UIKit

/// Words that explain a permission before the system asks for it.
struct PrimerContent: Equatable {
    enum Permission { case camera, location, notifications }

    let symbol: String
    let title: String
    let purpose: String
    let dataNote: String
    let deniedNote: String?
    let allowLabel: String

    init(_ permission: Permission, denied: Bool) {
        let name: String
        let allow: String
        switch permission {
        case .camera:
            name = "camera"
            symbol = "camera.fill"
            title = "Chụp khoản chi ngay lúc trả tiền"
            purpose = "Billet dùng camera để chụp món, hoá đơn hay nơi bạn vừa chi."
            dataNote = "Ảnh chỉ được lưu khi bạn bấm Lưu."
            allow = "Cho phép camera"
        case .location:
            name = "vị trí"
            symbol = "mappin.and.ellipse"
            title = "Nhớ khoản chi bằng nơi bạn đứng"
            purpose = "Billet gắn vị trí khi bạn chọn, để bạn xem lại khoản chi theo nơi chốn."
            dataNote = "Toạ độ được lưu cùng khoản chi; tên chỗ do điện thoại tra cứu. Tắt được trong Cài đặt."
            allow = "Cho phép vị trí"
        case .notifications:
            name = "thông báo"
            symbol = "bell.badge.fill"
            title = "Không bỏ sót khoản chi nào"
            purpose = "Billet nhắc bạn ghi chép, báo khi chi tiêu chạm hạn mức và gửi tóm tắt tuần, tháng."
            dataNote = "Billet chỉ gửi những thông báo bạn đã bật."
            allow = "Cho phép thông báo"
        }
        deniedNote = denied ? "Quyền \(name) đang tắt. Bật lại trong Cài đặt của điện thoại." : nil
        allowLabel = denied ? "Mở Cài đặt" : allow
    }
}

struct PermissionPrimer: View {
    let permission: PrimerContent.Permission
    let denied: Bool
    var onCamera = false
    var busy = false
    let allow: () -> Void
    var later: (() -> Void)?

    var body: some View {
        let content = PrimerContent(permission, denied: denied)
        VStack(spacing: 14) {
            Image(systemName: content.symbol)
                .font(.system(size: 34, weight: .semibold))
                .foregroundStyle(onCamera ? Color(hex: 0xF4B89C) : Theme.link)
                .frame(width: 84, height: 84)
                .background(onCamera ? Color.white.opacity(0.1) : Theme.peach, in: .circle)
                .accessibilityHidden(true)
            Text(content.title).font(.title3.bold()).accessibilityAddTraits(.isHeader)
            Group {
                Text(content.purpose)
                Text(content.dataNote)
            }
            .font(.subheadline)
            .foregroundStyle(onCamera ? .white.opacity(0.75) : Theme.secondary)
            if let note = content.deniedNote { Text(note).font(.subheadline.weight(.semibold)) }
            Button(content.allowLabel) {
                if denied { SystemSettings.open() } else { allow() }
            }
            .buttonStyle(.primary(busy: busy)).disabled(busy).padding(.top, 8)
            if let later {
                Button("Để sau", action: later)
                    .font(.subheadline.weight(.semibold)).frame(minHeight: 44).disabled(busy)
            }
        }
        .foregroundStyle(onCamera ? .white : Theme.text)
        .multilineTextAlignment(.center)
        .padding(24)
    }
}

@MainActor enum SystemSettings {
    static func open() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }
}
